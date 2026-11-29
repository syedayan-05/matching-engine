
package com.matchingengine.engine;

import java.util.List;
import java.util.Objects;

public record MatchResult(
        String orderId,
        OrderStatus status,
        long remainingQuantity,
        List<Trade> trades
) {

    public MatchResult {
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException(
                    "Order ID cannot be blank"
            );
        }

        Objects.requireNonNull(status, "Status cannot be null");

        if (remainingQuantity < 0) {
            throw new IllegalArgumentException(
                    "Remaining quantity cannot be negative"
            );
        }

        trades = List.copyOf(
                Objects.requireNonNull(trades, "Trades cannot be null")
        );
    }

    public long filledQuantity() {
        return trades.stream()
                .mapToLong(Trade::quantity)
                .sum();
    }
}
