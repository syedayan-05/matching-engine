
package com.matchingengine.service;

import com.matchingengine.api.dto.BookSnapshotResponse;
import com.matchingengine.api.dto.OrderRequest;
import com.matchingengine.api.dto.OrderResponse;

import com.matchingengine.engine.BookSnapshot;
import com.matchingengine.engine.MatchResult;
import com.matchingengine.engine.MatchingEngine;
import com.matchingengine.engine.Order;
import com.matchingengine.engine.Trade;
import com.matchingengine.pertsistence.OrderEntity;
import com.matchingengine.pertsistence.TradeEntity;
import com.matchingengine.pertsistence.repository.OrderRepository;
import com.matchingengine.pertsistence.repository.TradeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class OrderService {

    private final ConcurrentMap<String, MatchingEngine> engines =
            new ConcurrentHashMap<>();

    private final OrderRepository orderRepository;
    private final TradeRepository tradeRepository;

    public OrderService(
            OrderRepository orderRepository,
            TradeRepository tradeRepository
    ) {
        this.orderRepository = orderRepository;
        this.tradeRepository = tradeRepository;
    }

    @Transactional
    public OrderResponse submitOrder(OrderRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Order request cannot be null"
            );
        }

        Order order = request.toOrder();

        MatchingEngine engine = engines.computeIfAbsent(
                order.getSymbol(),
                MatchingEngine::new
        );

        synchronized (engine) {

            // Prevent duplicate persisted order IDs
            if (orderRepository.existsBySymbolAndOrderId(
                    order.getSymbol(),
                    order.getOrderId()
            )) {
                throw new IllegalArgumentException(
                        "Duplicate order ID: " + order.getOrderId()
                );
            }

            // Execute matching
            MatchResult result = engine.submit(order);

            // Save incoming order in its final state
            OrderEntity incomingEntity = OrderEntity.from(order);

            orderRepository.save(incomingEntity);

            // Calculate fills for previously resting orders
            Map<String, Long> restingOrderFills = new HashMap<>();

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

            // Update previously resting orders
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

            // Persist executed trades
            if (!result.trades().isEmpty()) {

                var tradeEntities = result.trades()
                        .stream()
                        .map(TradeEntity::from)
                        .toList();

                tradeRepository.saveAll(tradeEntities);
            }

            return OrderResponse.from(result);
        }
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

        MatchingEngine engine = engines.computeIfAbsent(
                symbol,
                MatchingEngine::new
        );

        BookSnapshot snapshot;

        synchronized (engine) {
            snapshot = engine.snapshot(depth);
        }

        return BookSnapshotResponse.from(snapshot);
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

        MatchingEngine engine = engines.get(symbol);

        if (engine == null) {
            return Optional.empty();
        }

        synchronized (engine) {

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
                                    "Order not found in database: " + orderId
                            )
                    );

            entity.setStatus(cancelled.get().getStatus());

            orderRepository.save(entity);

            return cancelled;
        }
    }
}
