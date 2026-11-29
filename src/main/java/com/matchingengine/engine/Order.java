package com.matchingengine.engine;

public class Order {
    private final String orderId;
    private final String symbol;
    private final Side side;
    private final OrderType type;
    private final long priceTicks;
    private final long originalQuantity;

    private final long  remainingQuantity;
    private OrderStatus status = OrderStatus.NEW;
    private long sequence;


}
