package com.matchingengine.api;

import com.matchingengine.api.dto.BookSnapshotResponse;
import com.matchingengine.api.dto.OrderRequest;
import com.matchingengine.api.dto.OrderResponse;
import com.matchingengine.engine.Order;
import com.matchingengine.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("v1/orders")
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> submitOrder(@RequestBody OrderRequest request){
        OrderResponse response = service.submitOrder(request);

        return  ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{symbol}/book")
    public ResponseEntity<BookSnapshotResponse> getOrderBook(@PathVariable String symbol,@RequestParam(defaultValue = "5") int depth){
        BookSnapshotResponse response = service.getOrderBook(symbol,depth);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{symbol}/{orderId}")
    public ResponseEntity<Order> cancelOrder(@PathVariable String symbol,@PathVariable String orderId){
        return service.cancelOrder(symbol, orderId)
                .map(ResponseEntity::ok)
                .orElseGet(()->ResponseEntity.notFound().build())       ;
    }
}
