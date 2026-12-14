
package com.matchingengine.service;

import com.matchingengine.api.dto.BookSnapshotResponse;
import com.matchingengine.api.dto.OrderRequest;
import com.matchingengine.api.dto.OrderResponse;

import com.matchingengine.engine.BookSnapshot;
import com.matchingengine.engine.MatchResult;
import com.matchingengine.engine.MatchingEngine;
import com.matchingengine.engine.Order;
import com.matchingengine.engine.OrderStatus;
import com.matchingengine.engine.OrderType;
import com.matchingengine.engine.Trade;

import com.matchingengine.pertsistence.OrderEntity;
import com.matchingengine.pertsistence.OutboxEventEntity;
import com.matchingengine.pertsistence.TradeEntity;
import com.matchingengine.pertsistence.repository.OrderRepository;
import com.matchingengine.pertsistence.repository.OutboxEventRepository;
import com.matchingengine.pertsistence.repository.TradeRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Service
public class OrderService {

    private final ConcurrentMap<String, MatchingEngine> engines =
            new ConcurrentHashMap<>();

    private final ConcurrentMap<String, ReentrantLock> engineLocks =
            new ConcurrentHashMap<>();

    private final OrderRepository orderRepository;
    private final TradeRepository tradeRepository;
    private final ObjectMapper objectMapper;
    private final OutboxEventRepository outboxEventRepository;

    public OrderService(
            OrderRepository orderRepository,
            TradeRepository tradeRepository,
            ObjectMapper objectMapper,
            OutboxEventRepository outboxEventRepository
    ) {
        this.orderRepository = orderRepository;
        this.tradeRepository = tradeRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OrderResponse submitOrder(OrderRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Order request cannot be null"
            );
        }

        Order order = request.toOrder();

        MatchingEngine engine = getOrCreateEngine(order.getSymbol());

        return executeWrite(
                order.getSymbol(),
                engine,
                order,
                () -> {

                    if (orderRepository.existsBySymbolAndOrderId(
                            order.getSymbol(),
                            order.getOrderId()
                    )) {
                        throw new IllegalArgumentException(
                                "Duplicate order ID: " + order.getOrderId()
                        );
                    }

                    MatchResult result = engine.submit(order);

                    OrderEntity incomingEntity = OrderEntity.from(order);
                    orderRepository.save(incomingEntity);

                    saveOutboxEvent(
                            "ORDER",
                            order.getOrderId(),
                            "ORDER-SUBMITTED",
                            Map.of(
                                    "orderId", order.getOrderId(),
                                    "symbol", order.getSymbol(),
                                    "side", order.getSide(),
                                    "type", order.getType(),
                                    "priceTicks", order.getPriceTicks(),
                                    "quantity", order.getOriginalQuantity()
                            )
                    );

                    Map<String, Long> restingOrderFills =
                            new HashMap<>();

                    for (Trade trade : result.trades()) {

                        if (!trade.buyOrderId().equals(order.getOrderId())) {
                            restingOrderFills.merge(
                                    trade.buyOrderId(),
                                    trade.quantity(),
                                    Math::addExact
                            );
                        }

                        if (!trade.sellOrderId().equals(order.getOrderId())) {
                            restingOrderFills.merge(
                                    trade.sellOrderId(),
                                    trade.quantity(),
                                    Math::addExact
                            );
                        }
                    }

                    for (Map.Entry<String, Long> entry
                            : restingOrderFills.entrySet()) {

                        OrderEntity restingEntity =
                                orderRepository.findBySymbolAndOrderId(
                                        order.getSymbol(),
                                        entry.getKey()
                                ).orElseThrow(() ->
                                        new IllegalStateException(
                                                "Persisted resting order not found: "
                                                        + entry.getKey()
                                        )
                                );

                        restingEntity.applyFill(entry.getValue());

                        orderRepository.save(restingEntity);
                    }

                    if (!result.trades().isEmpty()) {

                        var tradeEntities = result.trades()
                                .stream()
                                .map(TradeEntity::from)
                                .toList();

                        tradeRepository.saveAll(tradeEntities);

                        for (Trade trade : result.trades()) {
                            saveOutboxEvent(
                                    "TRADE",
                                    String.valueOf(trade.sequence()),
                                    "TRADE_EXECUTED",
                                    trade
                            );
                        }
                    }

                    return OrderResponse.from(result);
                }
        );
    }

    public BookSnapshotResponse getOrderBook(
            String symbol,
            int depth
    ) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        if (depth <= 0) {
            throw new IllegalArgumentException(
                    "Depth must be positive"
            );
        }

        MatchingEngine engine = getOrCreateEngine(symbol);

        ReentrantLock lock = getLock(symbol);

        lock.lock();

        try {
            BookSnapshot snapshot = engine.snapshot(depth);
            return BookSnapshotResponse.from(snapshot);
        } finally {
            lock.unlock();
        }
    }

    @Transactional
    public Optional<Order> cancelOrder(
            String symbol,
            String orderId
    ) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "Order ID cannot be blank"
            );
        }

        // Recover engine if it has not been loaded yet.
        MatchingEngine engine = getOrCreateEngine(symbol);

        return executeWrite(
                symbol,
                engine,
                null,
                () -> {

                    Optional<Order> cancelled =
                            engine.cancel(orderId);

                    if (cancelled.isEmpty()) {
                        return Optional.empty();
                    }

                    OrderEntity entity =
                            orderRepository.findBySymbolAndOrderId(
                                    symbol,
                                    orderId
                            ).orElseThrow(() ->
                                    new IllegalStateException(
                                            "Order not found in database: "
                                                    + orderId
                                    )
                            );

                    entity.setStatus(cancelled.get().getStatus());

                    orderRepository.save(entity);

                    saveOutboxEvent(
                            "ORDER",
                            orderId,
                            "ORDER_CANCELLED",
                            Map.of(
                                    "orderId", orderId,
                                    "symbol", symbol,
                                    "status", cancelled.get().getStatus()
                            )
                    );

                    return cancelled;
                }
        );
    }

    private <T> T executeWrite(
            String symbol,
            MatchingEngine engine,
            Order additionalOrder,
            Supplier<T> action
    ) {

        ReentrantLock lock = getLock(symbol);

        lock.lock();

        MatchingEngine.StateSnapshot snapshot =
                engine.snapshotState(additionalOrder);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {

                        @Override
                        public void afterCompletion(int status) {

                            try {
                                if (status != STATUS_COMMITTED) {
                                    engine.restoreState(snapshot);
                                }
                            } finally {
                                lock.unlock();
                            }
                        }
                    }
            );

            return action.get();
        }

        try {
            return action.get();

        } catch (RuntimeException | Error exception) {

            engine.restoreState(snapshot);

            throw exception;

        } finally {
            lock.unlock();
        }
    }

    private void saveOutboxEvent(
            String aggregateType,
            String aggregateId,
            String eventType,
            Object payload
    ) {

        try {
            String json = objectMapper.writeValueAsString(payload);

            OutboxEventEntity eventEntity =
                    OutboxEventEntity.create(
                            aggregateType,
                            aggregateId,
                            eventType,
                            json
                    );

            outboxEventRepository.save(eventEntity);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to create outbox event",
                    e
            );
        }
    }

    // Load database state when creating an engine for the first time.
    private MatchingEngine getOrCreateEngine(String symbol) {

        return engines.computeIfAbsent(symbol, key -> {

            List<OrderEntity> persistedOrders =
                    orderRepository
                            .findBySymbolOrderBySequenceAscCreatedAtAscIdAsc(
                                    key
                            );

            Set<String> acceptedOrderIds = persistedOrders.stream()
                    .map(OrderEntity::getOrderId)
                    .collect(java.util.stream.Collectors.toSet());

            long lastOrderSequence = persistedOrders.stream()
                    .mapToLong(OrderEntity::getSequence)
                    .max()
                    .orElse(0L);

            List<Order> restoredRestingOrders = persistedOrders.stream()
                    .filter(entity -> entity.getStatus().isActive())
                    .filter(entity -> entity.getRemainingQuantity() > 0)
                    .map(entity -> {

                        if (entity.getType() != OrderType.LIMIT) {
                            throw new IllegalStateException(
                                    "Active MARKET order found during recovery: "
                                            + entity.getOrderId()
                            );
                        }

                        return entity.toOrder();
                    })
                    .toList();

            long lastTradeSequence =
                    tradeRepository.findMaxTradeSequenceBySymbol(key);

            return new MatchingEngine(
                    key,
                    lastOrderSequence,
                    lastTradeSequence,
                    restoredRestingOrders,
                    acceptedOrderIds
            );
        });
    }

    private ReentrantLock getLock(String symbol) {

        return engineLocks.computeIfAbsent(
                symbol,
                ignored -> new ReentrantLock()
        );
    }
}
