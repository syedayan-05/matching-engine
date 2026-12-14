
package com.matchingengine.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;

public final class MatchingEngine {

    private final String symbol;

    private final OrderBook orderBook = new OrderBook();

    private final Set<String> acceptedOrderIds = new HashSet<>();

    private long nextOrderSequence = 0;
    private long nextTradeSequence = 0;

    private record OrderState(
            long remainingQuantity,
            OrderStatus status,
            long sequence
    ) {}

    public static final class StateSnapshot {

        private final List<Order> restingOrders;
        private final Map<Order, OrderState> orderStates;
        private final Set<String> acceptedOrderIds;
        private final long nextOrderSequence;
        private final long nextTradeSequence;

        private StateSnapshot(
                List<Order> restingOrders,
                Map<Order, OrderState> orderStates,
                Set<String> acceptedOrderIds,
                long nextOrderSequence,
                long nextTradeSequence
        ) {
            this.restingOrders = restingOrders;
            this.orderStates = orderStates;
            this.acceptedOrderIds = acceptedOrderIds;
            this.nextOrderSequence = nextOrderSequence;
            this.nextTradeSequence = nextTradeSequence;
        }
    }

    public StateSnapshot snapshotState(Order additionalOrder) {

        List<Order> restingOrders =
                orderBook.ordersInPriorityOrder();

        Map<Order, OrderState> states = new HashMap<>();

        for (Order order : restingOrders) {
            states.put(
                    order,
                    new OrderState(
                            order.getRemainingQuantity(),
                            order.getStatus(),
                            order.getSequence()
                    )
            );
        }

        if (additionalOrder != null) {
            states.put(
                    additionalOrder,
                    new OrderState(
                            additionalOrder.getRemainingQuantity(),
                            additionalOrder.getStatus(),
                            additionalOrder.getSequence()
                    )
            );
        }

        return new StateSnapshot(
                restingOrders,
                states,
                Set.copyOf(acceptedOrderIds),
                nextOrderSequence,
                nextTradeSequence
        );
    }

    public void restoreState(StateSnapshot snapshot) {

        Objects.requireNonNull(snapshot, "Snapshot cannot be null");

        snapshot.orderStates.forEach((order, state) ->
                order.restoreState(
                        state.remainingQuantity(),
                        state.status(),
                        state.sequence()
                )
        );

        orderBook.restore(snapshot.restingOrders);

        acceptedOrderIds.clear();
        acceptedOrderIds.addAll(snapshot.acceptedOrderIds);

        nextOrderSequence = snapshot.nextOrderSequence;
        nextTradeSequence = snapshot.nextTradeSequence;
    }

    public MatchingEngine(String symbol) {
        this(symbol, 0L);
    }

    public MatchingEngine(String symbol, long initialTradeSequence) {
        this(symbol, 0L, initialTradeSequence, List.of(), Set.of());
    }

    // Constructor used during database recovery.
    public MatchingEngine(
            String symbol,
            long initialOrderSequence,
            long initialTradeSequence,
            List<Order> restoredRestingOrders,
            Set<String> restoredAcceptedOrderIds
    ) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("Symbol cannot be blank");
        }

        if (initialOrderSequence < 0 || initialTradeSequence < 0) {
            throw new IllegalArgumentException(
                    "Initial sequences cannot be negative"
            );
        }

        Objects.requireNonNull(
                restoredRestingOrders,
                "Restored orders cannot be null"
        );

        Objects.requireNonNull(
                restoredAcceptedOrderIds,
                "Accepted IDs cannot be null"
        );

        this.symbol = symbol;
        this.nextOrderSequence = initialOrderSequence;
        this.nextTradeSequence = initialTradeSequence;

        for (String orderId : restoredAcceptedOrderIds) {
            if (orderId == null || orderId.isBlank()) {
                throw new IllegalArgumentException(
                        "Persisted order ID cannot be blank"
                );
            }
            acceptedOrderIds.add(orderId);
        }

        for (Order order : restoredRestingOrders) {

            if (!symbol.equals(order.getSymbol())) {
                throw new IllegalArgumentException(
                        "Restored order symbol does not match engine"
                );
            }

            if (order.getType() != OrderType.LIMIT
                    || !order.getStatus().isActive()
                    || order.getRemainingQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Invalid resting order during recovery"
                );
            }

            if (!acceptedOrderIds.contains(order.getOrderId())) {
                throw new IllegalArgumentException(
                        "Resting order ID missing from accepted IDs"
                );
            }

            this.nextOrderSequence = Math.max(
                    this.nextOrderSequence,
                    order.getSequence()
            );
        }

        // The repository supplies orders in deterministic priority order.
        orderBook.restore(restoredRestingOrders);

        validateRecoveredBook();
    }

    private void validateRecoveredBook() {

        OptionalLong bid = bestBid();
        OptionalLong ask = bestAsk();

        if (bid.isPresent()
                && ask.isPresent()
                && bid.getAsLong() >= ask.getAsLong()) {

            throw new IllegalStateException(
                    "Recovered order book is crossed for symbol: " + symbol
            );
        }
    }

    public MatchResult submit(Order order) {

        Objects.requireNonNull(order, "Order cannot be null");

        if (!symbol.equals(order.getSymbol())) {
            throw new IllegalArgumentException(
                    "Order symbol does not match this engine"
            );
        }

        if (order.getStatus() != OrderStatus.NEW) {
            throw new IllegalArgumentException(
                    "Only NEW orders can be submitted"
            );
        }

        if (acceptedOrderIds.contains(order.getOrderId())) {
            throw new IllegalArgumentException(
                    "Duplicate order ID: " + order.getOrderId()
            );
        }

        nextOrderSequence = Math.incrementExact(nextOrderSequence);
        order.assignSequence(nextOrderSequence);

        acceptedOrderIds.add(order.getOrderId());

        List<Trade> trades = new ArrayList<>();

        while (order.getRemainingQuantity() > 0) {

            Order restingOrder = order.getSide() == Side.BUY
                    ? orderBook.bestAskOrder()
                    : orderBook.bestBidOrder();

            if (restingOrder == null) {
                break;
            }

            if (!canMatch(order, restingOrder)) {
                break;
            }

            long executionQuantity = Math.min(
                    order.getRemainingQuantity(),
                    restingOrder.getRemainingQuantity()
            );

            long executionPrice = restingOrder.getPriceTicks();

            String buyOrderId = order.getSide() == Side.BUY
                    ? order.getOrderId()
                    : restingOrder.getOrderId();

            String sellOrderId = order.getSide() == Side.SELL
                    ? order.getOrderId()
                    : restingOrder.getOrderId();

            order.fill(executionQuantity);
            restingOrder.fill(executionQuantity);

            nextTradeSequence = Math.incrementExact(nextTradeSequence);

            Trade trade = new Trade(
                    nextTradeSequence,
                    symbol,
                    buyOrderId,
                    sellOrderId,
                    executionPrice,
                    executionQuantity
            );

            trades.add(trade);

            if (restingOrder.getStatus() == OrderStatus.FILLED) {
                orderBook.remove(restingOrder);
            }
        }

        if (order.getRemainingQuantity() > 0) {

            if (order.getType() == OrderType.LIMIT) {
                orderBook.add(order);
            } else {
                order.cancel();
            }
        }

        return new MatchResult(
                order.getOrderId(),
                order.getStatus(),
                order.getRemainingQuantity(),
                trades
        );
    }

    private boolean canMatch(Order incoming, Order resting) {

        if (incoming.getType() == OrderType.MARKET) {
            return true;
        }

        if (incoming.getSide() == Side.BUY) {
            return incoming.getPriceTicks()
                    >= resting.getPriceTicks();
        }

        return incoming.getPriceTicks()
                <= resting.getPriceTicks();
    }

    public Optional<Order> cancel(String orderId) {

        if (orderId == null || orderId.isBlank()) {
            return Optional.empty();
        }

        Order order = orderBook.getRestingOrder(orderId);

        if (order == null) {
            return Optional.empty();
        }

        if (!order.getStatus().isActive()) {
            throw new IllegalStateException(
                    "Inactive order found in order book"
            );
        }

        if (!orderBook.remove(order)) {
            throw new IllegalStateException(
                    "Failed to remove order from order book"
            );
        }

        order.cancel();

        return Optional.of(order);
    }

    public OptionalLong bestBid() {

        Order order = orderBook.bestBidOrder();

        return order == null
                ? OptionalLong.empty()
                : OptionalLong.of(order.getPriceTicks());
    }

    public OptionalLong bestAsk() {

        Order order = orderBook.bestAskOrder();

        return order == null
                ? OptionalLong.empty()
                : OptionalLong.of(order.getPriceTicks());
    }

    public int restingOrderCount() {
        return orderBook.restingOrderCount();
    }

    public String getSymbol() {
        return symbol;
    }

    public BookSnapshot snapshot(int depth) {
        return orderBook.snapshot(symbol, depth);
    }
}
