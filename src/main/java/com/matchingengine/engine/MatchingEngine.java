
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

    // Prevent reuse of an order ID, even after completion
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

        // Also capture the incoming order before submission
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

        // Restore mutable state of every captured order
        snapshot.orderStates.forEach((order, state) ->
                order.restoreState(
                        state.remainingQuantity(),
                        state.status(),
                        state.sequence()
                )
        );

        // Rebuild the original order book
        orderBook.restore(snapshot.restingOrders);

        // Restore accepted IDs and sequence counters
        acceptedOrderIds.clear();
        acceptedOrderIds.addAll(snapshot.acceptedOrderIds);

        nextOrderSequence = snapshot.nextOrderSequence;
        nextTradeSequence = snapshot.nextTradeSequence;
    }


    public MatchingEngine(String symbol) {
        this(symbol, 0L);
    }

    public MatchingEngine(String symbol, long initialTradeSequence) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        if (initialTradeSequence < 0) {
            throw new IllegalArgumentException(
                    "Initial trade sequence cannot be negative"
            );
        }

        this.symbol = symbol;
        this.nextTradeSequence = initialTradeSequence;
    }


    // Submit a new order and execute matching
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

        // Assign time priority
        nextOrderSequence = Math.incrementExact(nextOrderSequence);
        order.assignSequence(nextOrderSequence);

        acceptedOrderIds.add(order.getOrderId());

        List<Trade> trades = new ArrayList<>();

        // Match against the opposite side of the book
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

            // Update both orders
            order.fill(executionQuantity);
            restingOrder.fill(executionQuantity);

            // Create immutable trade record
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

            // Remove completely filled resting order
            if (restingOrder.getStatus() == OrderStatus.FILLED) {
                orderBook.remove(restingOrder);
            }
        }

        // Handle unfilled incoming quantity
        if (order.getRemainingQuantity() > 0) {

            if (order.getType() == OrderType.LIMIT) {
                orderBook.add(order);
            } else {
                // MARKET orders must never rest in the book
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

    // Check whether incoming order can match resting order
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

    // Cancel a resting order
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

    // Best BUY price
    public OptionalLong bestBid() {

        Order order = orderBook.bestBidOrder();

        return order == null
                ? OptionalLong.empty()
                : OptionalLong.of(order.getPriceTicks());
    }

    // Best SELL price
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

    public BookSnapshot snapshot(int depth){
            return orderBook.snapshot(symbol,depth);
    }
}
