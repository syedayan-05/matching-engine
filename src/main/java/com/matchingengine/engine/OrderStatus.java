package com.matchingengine.engine;

public enum OrderStatus {
    NEW,
    PARTIALLY_FAILED,
    FILLED,
    CANCELLED;

    public boolean isActive(){
        return this == NEW || this == PARTIALLY_FAILED;
    }
}
