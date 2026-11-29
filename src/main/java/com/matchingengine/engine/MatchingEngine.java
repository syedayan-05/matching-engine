
package com.matchingengine.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

public final class MatchingEngine {

    private final String symbol;

    private final OrderBook orderBook = new OrderBook();

    // Prevent reuse of an order ID, even after completion
    private final Set<String> acceptedOrderIds = new HashSet<>();

    private long nextOrderSequence = 0;
    private long nextTradeSequence = 0;

    public MatchingEngine(String symbol) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        this.symbol = symbol;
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
