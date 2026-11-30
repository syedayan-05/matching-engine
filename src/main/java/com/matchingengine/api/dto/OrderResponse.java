
package com.matchingengine.api.dto;

import com.matchingengine.engine.MatchResult;
import com.matchingengine.engine.Trade;

import java.util.List;

public record OrderResponse(

        String orderId,
        String status,
        long filledQuantity,
        long remainingQuantity,
        List<TradeResponse> trades

) {

    public OrderResponse {
        trades = List.copyOf(trades);
    }

    public static OrderResponse from(MatchResult result) {

        List<TradeResponse> tradeResponses =
                result.trades()
                        .stream()
                        .map(TradeResponse::from)
                        .toList();

        return new OrderResponse(
                result.orderId(),
                result.status().name(),
                result.filledQuantity(),
                result.remainingQuantity(),
                tradeResponses
        );
    }

    public record TradeResponse(

            long sequence,
            String symbol,
            String buyOrderId,
            String sellOrderId,
            long priceTicks,
            long quantity

    ) {

        public static TradeResponse from(Trade trade) {

            return new TradeResponse(
                    trade.sequence(),
                    trade.symbol(),
                    trade.buyOrderId(),
                    trade.sellOrderId(),
                    trade.priceTicks(),
                    trade.quantity()
            );
        }
    }
}
