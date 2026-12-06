
package com.matchingengine.api.dto;

import com.matchingengine.engine.BookLevel;
import com.matchingengine.engine.BookSnapshot;

import java.util.List;

public record BookSnapshotResponse(
        String symbol,
        List<BookLevelResponse> bids,
        List<BookLevelResponse> asks
) {

    public BookSnapshotResponse {
        bids = List.copyOf(bids);
        asks = List.copyOf(asks);
    }

    public static BookSnapshotResponse from(BookSnapshot snapshot) {

        List<BookLevelResponse> bidResponses =
                snapshot.bids()
                        .stream()
                        .map(BookLevelResponse::from)
                        .toList();

        List<BookLevelResponse> askResponses =
                snapshot.asks()
                        .stream()
                        .map(BookLevelResponse::from)
                        .toList();

        return new BookSnapshotResponse(
                snapshot.symbol(),
                bidResponses,
                askResponses
        );
    }

    public record BookLevelResponse(
            long priceTicks,
            long totalQuantity,
            int orderCount
    ) {

        public static BookLevelResponse from(BookLevel level) {
            return new BookLevelResponse(
                    level.priceTicks(),
                    level.totalQuantity(),
                    level.orderCount()
            );
        }
    }
}
