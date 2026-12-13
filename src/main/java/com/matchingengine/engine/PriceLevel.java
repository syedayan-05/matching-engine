package com.matchingengine.engine;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;

final class PriceLevel {
    private final ArrayDeque<Order> orders = new ArrayDeque<>();

    void addLast(Order order){
        Objects.requireNonNull(order,"Order cannot be null");

        if (order.getRemainingQuantity() <= 0){
            throw new IllegalArgumentException("Order must have remaining quantity");
        }
        orders.addLast(order);

    }
    Order peekFirst() {
        return orders.peekFirst();
    }

    Order removeFirst(){
        return  orders.removeFirst();
    }

    boolean isEmpty(){
        return orders.isEmpty();
    }
    int orderCount(){

        return orders.size();
    }


    boolean remove(Order order){
        return  orders.remove(order);
    }

    long totalQuantity(){
        long total = 0;

        for (Order order : orders)
            total = Math.addExact(total, order.getRemainingQuantity());

        return total;
    }

    List<Order> orderSnapshot(){
        return List.copyOf(orders);
    }
}
