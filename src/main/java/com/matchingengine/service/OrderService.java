
package com.matchingengine.service;

import com.matchingengine.api.dto.BookSnapshotResponse;
import com.matchingengine.api.dto.OrderRequest;
import com.matchingengine.api.dto.OrderResponse;
import com.matchingengine.engine.BookSnapshot;
import com.matchingengine.engine.MatchResult;
import com.matchingengine.engine.MatchingEngine;
import com.matchingengine.engine.Order;

import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class OrderService {

    private final ConcurrentMap<String, MatchingEngine> engines =
            new ConcurrentHashMap<>();

    public OrderResponse submitOrder(OrderRequest request) {

        Objects.requireNonNull(request, "Order request cannot be null");

        Order order = request.toOrder();

        MatchingEngine engine = engines.computeIfAbsent(
                order.getSymbol(),
                MatchingEngine::new
        );

        MatchResult result;

        synchronized (engine) {
            result = engine.submit(order);
        }

        return OrderResponse.from(result);
    }

    public BookSnapshotResponse getOrderBook(String symbol,int depth){
        if (symbol==null||symbol.isBlank())
            throw new IllegalArgumentException("symbol cannot be blank");

        if (depth<=0)
            throw new IllegalArgumentException("Depth mut be positive");

        MatchingEngine engine =engines.computeIfAbsent(symbol,MatchingEngine::new);
        BookSnapshot snapshot;
        synchronized (engine){
            snapshot=engine.snapshot(depth);
        }

        return BookSnapshotResponse.from(snapshot);
    }

    public Optional<Order> cancelOrder(String symbol,String orderId){

        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("Symbol cannot be blank");
        }

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("Order ID cannot be blank");
        }
        MatchingEngine engine = engines.get(symbol);
        if (engine==null)
            return Optional.empty();

        synchronized (engine) {
            return engine.cancel(orderId);
        }
    }
}
