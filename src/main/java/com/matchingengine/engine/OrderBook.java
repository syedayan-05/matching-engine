
package com.matchingengine.engine;

import java.util.*;

final class OrderBook {

    // BUY: highest price first
    private final TreeMap<Long, PriceLevel> bids =
            new TreeMap<>(Comparator.reverseOrder());

    // SELL: lowest price first
    private final TreeMap<Long, PriceLevel> asks =
            new TreeMap<>();

    // Fast lookup of resting orders by ID
    private final Map<String, Order> restingById =
            new HashMap<>();

    // Add a resting LIMIT order to the order book
    void add(Order order) {

        if (order == null) {
            throw new IllegalArgumentException(
                    "Order cannot be null"
            );
        }

        if (order.getType() != OrderType.LIMIT) {
            throw new IllegalArgumentException(
                    "Only LIMIT orders can rest in the order book"
            );
        }

        if (!order.getStatus().isActive()
                || order.getRemainingQuantity() <= 0) {
            throw new IllegalArgumentException(
                    "Only active orders with remaining quantity can rest"
            );
        }

        if (order.getSequence() <= 0) {
            throw new IllegalArgumentException(
                    "Order must have a sequence before entering the book"
            );
        }

        if (restingById.containsKey(order.getOrderId())) {
            throw new IllegalArgumentException(
                    "Duplicate resting order ID: " + order.getOrderId()
            );
        }

        TreeMap<Long, PriceLevel> sideBook =
                order.getSide() == Side.BUY ? bids : asks;

        PriceLevel level = sideBook.computeIfAbsent(
                order.getPriceTicks(),
                price -> new PriceLevel()
        );

        level.addLast(order);
        restingById.put(order.getOrderId(), order);
    }

    // Remove a specific resting order
    boolean remove(Order order) {

        if (order == null) {
            return false;
        }

        Order existing = restingById.get(order.getOrderId());

        if (existing != order) {
            return false;
        }

        TreeMap<Long, PriceLevel> sideBook =
                order.getSide() == Side.BUY ? bids : asks;

        PriceLevel level = sideBook.get(order.getPriceTicks());

        if (level == null || !level.remove(order)) {
            throw new IllegalStateException(
                    "Order book is inconsistent for order: "
                            + order.getOrderId()
            );
        }

        restingById.remove(order.getOrderId());

        // Remove empty price levels
        if (level.isEmpty()) {
            sideBook.remove(order.getPriceTicks());
        }

        return true;
    }

    // Get the best BUY order
    Order bestBidOrder() {

        if (bids.isEmpty()) {
            return null;
        }

        return bids.firstEntry().getValue().peekFirst();
    }

    // Get the best SELL order
    Order bestAskOrder() {

        if (asks.isEmpty()) {
            return null;
        }

        return asks.firstEntry().getValue().peekFirst();
    }

    // Find a resting order using its ID
    Order getRestingOrder(String orderId) {
        return restingById.get(orderId);
    }

    // Total number of resting orders
    int restingOrderCount() {
        return restingById.size();
    }

    boolean isEmpty() {
        return restingById.isEmpty();
    }


    List<Order> ordersInPriorityOrder(){
        List<Order> orders = new ArrayList<>();
        // BUY orders: highest price first, FIFO within each level
        for (PriceLevel level : bids.values()){
            orders.addAll(level.orderSnapshot());
        }
        for (PriceLevel level : bids.values()){
            orders.addAll(level.orderSnapshot());
        }
        return List.copyOf(orders);
    }

    void restore(List<Order> orders) {

        bids.clear();
        asks.clear();
        restingById.clear();

        for (Order order : orders) {
            add(order);
        }
    }

    BookSnapshot snapshot(String symbol, int depth) {

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        if (depth <= 0) {
            throw new IllegalArgumentException(
                    "Snapshot depth must be positive"
            );
        }

        List<BookLevel> bidLevels = new ArrayList<>();
        List<BookLevel> askLevels = new ArrayList<>();

        // Collect BUY price levels
        for (var entry : bids.entrySet()) {

            if (bidLevels.size() >= depth) {
                break;
            }

            PriceLevel level = entry.getValue();

            bidLevels.add(
                    new BookLevel(
                            entry.getKey(),
                            level.totalQuantity(),
                            level.orderCount()
                    )
            );
        }

        // Collect SELL price levels
        for (var entry : asks.entrySet()) {

            if (askLevels.size() >= depth) {
                break;
            }

            PriceLevel level = entry.getValue();

            askLevels.add(
                    new BookLevel(
                            entry.getKey(),
                            level.totalQuantity(),
                            level.orderCount()
                    )
            );
        }

        return new BookSnapshot(
                symbol,
                bidLevels,
                askLevels
        );
    }

}
