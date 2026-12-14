
package com.matchingengine.pertsistence;

import com.matchingengine.engine.Order;
import com.matchingengine.engine.OrderStatus;
import com.matchingengine.engine.OrderType;
import com.matchingengine.engine.Side;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
        name = "orders",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_orders_symbol_order_id",
                columnNames = {"symbol", "order_id"}
        )
)
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private String orderId;

    @Column(nullable = false)
    private String symbol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Side side;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderType type;

    @Column(nullable = false)
    private long priceTicks;

    @Column(nullable = false)
    private long originalQuantity;

    @Column(nullable = false)
    private long remainingQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false)
    private long sequence;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected OrderEntity() {
    }

    public static OrderEntity from(Order order) {

        OrderEntity entity = new OrderEntity();

        entity.orderId = order.getOrderId();
        entity.symbol = order.getSymbol();
        entity.side = order.getSide();
        entity.type = order.getType();
        entity.priceTicks = order.getPriceTicks();
        entity.originalQuantity = order.getOriginalQuantity();
        entity.remainingQuantity = order.getRemainingQuantity();
        entity.status = order.getStatus();
        entity.sequence = order.getSequence();

        return entity;
    }

    // Convert persisted entity into engine order.
    public Order toOrder() {

        return Order.restore(
                orderId,
                symbol,
                side,
                type,
                priceTicks,
                originalQuantity,
                remainingQuantity,
                status,
                sequence
        );
    }

    @PrePersist
    protected void onCreate() {

        Instant now = Instant.now();

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void applyFill(long quantity) {

        if (quantity <= 0 || quantity > remainingQuantity) {
            throw new IllegalArgumentException("Invalid fill quantity");
        }

        remainingQuantity -= quantity;

        status = remainingQuantity == 0
                ? OrderStatus.FILLED
                : OrderStatus.PARTIALLY_FILLED;
    }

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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }
}
