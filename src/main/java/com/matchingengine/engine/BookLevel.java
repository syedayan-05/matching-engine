package com.matchingengine.engine;

public record BookLevel(long priceTicks,long totalQuantity,int orderCount) {
    public BookLevel{
        if (priceTicks <= 0)
            throw new IllegalArgumentException("Price must be positive");

        if(totalQuantity<=0)
            throw new IllegalArgumentException("Total quantity must be positive");

        if (orderCount <= 0)
            throw new IllegalArgumentException("Order count must be positive");
    }
}
