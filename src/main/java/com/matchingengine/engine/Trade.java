package com.matchingengine.engine;
public record Trade(
            long sequence,
            String symbol,
            String buyOrderId,
            String sellOrderId,
            long priceTicks,
            long quantity
    ) {

        public Trade {
            if (sequence <= 0) {
                throw new IllegalArgumentException(
                        "Trade sequence must be positive"
                );
            }

            if (symbol == null || symbol.isBlank()) {
                throw new IllegalArgumentException(
                        "Symbol cannot be blank"
                );
            }
            if (buyOrderId == null || buyOrderId.isBlank()
                    || sellOrderId == null || sellOrderId.isBlank()) {
                throw new IllegalArgumentException(
                        "Order IDs cannot be blank"
                );
            }

            if (priceTicks <= 0 || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Trade price and quantity must be positive"
                );
            }
        }
    }
