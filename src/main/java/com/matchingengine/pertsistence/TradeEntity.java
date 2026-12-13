package com.matchingengine.pertsistence;

import com.matchingengine.engine.Trade;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
        name = "trades",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_trades_symbol_sequence",
                columnNames = {"symbol", "trade_sequence"}
        )
)
public class TradeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trade_sequence", nullable = false)
    private long tradeSequence;

    @Column(nullable = false)
    private String symbol;

    @Column(nullable = false)
    private String buyOrderId;

    @Column(nullable = false)
    private String sellOrderId;

    @Column(nullable = false)
    private long priceTicks;

    @Column(nullable = false)
    private long quantity;

    @Column(nullable = false, updatable = false)
    private Instant executedAt;

    protected TradeEntity() {
    }

    public static TradeEntity from(Trade trade) {
        TradeEntity entity = new TradeEntity();

        entity.tradeSequence = trade.sequence();
        entity.symbol = trade.symbol();
        entity.buyOrderId = trade.buyOrderId();
        entity.sellOrderId = trade.sellOrderId();
        entity.priceTicks = trade.priceTicks();
        entity.quantity = trade.quantity();

        return entity;
    }

    @PrePersist
    protected void onCreate() {
        executedAt = Instant.now();
    }
}
