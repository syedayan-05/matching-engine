
package com.matchingengine.api.dto;

import com.matchingengine.engine.Order;
import com.matchingengine.engine.OrderType;
import com.matchingengine.engine.Side;

public record OrderRequest(

        String orderId,
        String symbol,
        Side side,
        OrderType type,
        Long priceTicks,
        long quantity

) {

    public OrderRequest {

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

        if (side == null) {
            throw new IllegalArgumentException(
                    "Order side cannot be null"
            );
        }

        if (type == null) {
            throw new IllegalArgumentException(
                    "Order type cannot be null"
            );
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be positive"
            );
        }

        if (type == OrderType.LIMIT) {

            if (priceTicks == null || priceTicks <= 0) {
                throw new IllegalArgumentException(
                        "LIMIT order requires a positive price"
                );
            }

        } else if (priceTicks != null) {

            throw new IllegalArgumentException(
                    "MARKET order must not contain a price"
            );
        }
    }

    public Order toOrder() {

        if (type == OrderType.LIMIT) {

            return Order.limit(
                    orderId,
                    symbol,
                    side,
                    priceTicks,
                    quantity
            );
        }

        return Order.market(
                orderId,
                symbol,
                side,
                quantity
        );
    }
}
