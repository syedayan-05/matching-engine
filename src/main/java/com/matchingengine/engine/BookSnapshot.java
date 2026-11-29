package com.matchingengine.engine;

import java.util.List;
import java.util.Objects;

public record BookSnapshot(String symbol, List<BookLevel> bids,List<BookLevel> asks) {
    public BookSnapshot{
        if(symbol==null || symbol.isBlank())
            throw new IllegalArgumentException("Symbol cannot be blank");

        bids = List.copyOf(Objects.requireNonNull(bids,"Bids cannot be null"));

        asks = List.copyOf(Objects.requireNonNull(asks,"Asks cannot be null"));

    }
}
