
package com.matchingengine.engine;

import java.util.Objects;

public final class Order {

    // Immutable order details
    private final String orderId;
    private final String symbol;
    private final Side side;
    private final OrderType type;
    private final long priceTicks;
    private final long originalQuantity;

    // Mutable order state
    private long remainingQuantity;
    private OrderStatus status;
    private long sequence;

    // Private constructor: objects are created through factory methods
    private Order(
            String orderId,
            String symbol,
            Side side,
            OrderType type,
            long priceTicks,
            long quantity
    ) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "Order ID cannot be blank"
            );
        }

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException(
                    "Symbol cannot be blank"
            );
        }

        this.side = Objects.requireNonNull(
                side, "Side cannot be null"
        );

        this.type = Objects.requireNonNull(
                type, "Order type cannot be null"
        );

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Order quantity must be positive"
            );
        }

        if (type == OrderType.LIMIT && priceTicks <= 0) {
            throw new IllegalArgumentException(
                    "Limit order price must be positive"
            );
        }

        if (type == OrderType.MARKET && priceTicks != 0) {
            throw new IllegalArgumentException(
                    "Market order price must be zero"
            );
        }

        this.orderId = orderId;
        this.symbol = symbol;
        this.priceTicks = priceTicks;
        this.originalQuantity = quantity;

        this.remainingQuantity = quantity;
        this.status = OrderStatus.NEW;
        this.sequence = 0;
    }

    // Factory method for LIMIT orders
    public static Order limit(
            String orderId,
            String symbol,
            Side side,
            long priceTicks,
            long quantity
    ) {
        return new Order(
                orderId,
                symbol,
                side,
                OrderType.LIMIT,
                priceTicks,
                quantity
        );
    }

    // Factory method for MARKET orders
    public static Order market(
            String orderId,
            String symbol,
            Side side,
            long quantity
    ) {
        return new Order(
                orderId,
                symbol,
                side,
                OrderType.MARKET,
                0,
                quantity
        );
    }

    // Called by the matching engine
    void fill(long quantity) {

        if (quantity <= 0 || quantity > remainingQuantity) {
            throw new IllegalArgumentException(
                    "Invalid fill quantity"
            );
        }

        if (!status.isActive()) {
            throw new IllegalStateException(
                    "Order is not active"
            );
        }

        remainingQuantity -= quantity;

        if (remainingQuantity == 0) {
            status = OrderStatus.FILLED;
        } else {
            status = OrderStatus.PARTIALLY_FILLED;
        }
    }

    // Cancel an active order
    void cancel() {

        if (!status.isActive()) {
            throw new IllegalStateException(
                    "Only active orders can be cancelled"
            );
        }

        if (getFilledQuantity()>0)
            status=OrderStatus.PARTIALLY_FILLED_CANCELLED;
        else
            status = OrderStatus.CANCELLED;
    }

    // Assign time-priority sequence
    void assignSequence(long sequence) {

        if (sequence <= 0 || this.sequence != 0) {
            throw new IllegalArgumentException(
                    "Invalid or already assigned sequence"
            );
        }

        this.sequence = sequence;
    }

    // Getters
    public String getOrderId() {
        return orderId;
    }

    public String getSymbol() {
        return symbol;
    }

    public Side getSide() {
        return side;
    }

    public OrderType getType() {
        return type;
    }

    public long getPriceTicks() {
        return priceTicks;
    }

    public long getOriginalQuantity() {
        return originalQuantity;
    }

    public long getRemainingQuantity() {
        return remainingQuantity;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public long getSequence() {
        return sequence;
    }

    //Restore mutable state during engine rollback
    void restoreState(long remainingQuantity,OrderStatus status,long sequence){
        if (remainingQuantity<0 || remainingQuantity>originalQuantity) {
            throw new IllegalArgumentException("Invalid Remaining Quantity");
        }

        if (status==null||sequence<0){
            throw new IllegalArgumentException("Invalid order state");

        }
        this.remainingQuantity=remainingQuantity;
        this.status=status;
        this.sequence=sequence;
    }

    // Derived values
    public long getFilledQuantity() {
        return originalQuantity - remainingQuantity;
    }

    public boolean isFilled() {
        return status == OrderStatus.FILLED;
    }

    @Override
    public String toString() {
        return "Order{" +
                "orderId='" + orderId + '\'' +
                ", symbol='" + symbol + '\'' +
                ", side=" + side +
                ", type=" + type +
                ", priceTicks=" + priceTicks +
                ", originalQuantity=" + originalQuantity +
                ", remainingQuantity=" + remainingQuantity +
                ", status=" + status +
                ", sequence=" + sequence +
                '}';
    }

}
