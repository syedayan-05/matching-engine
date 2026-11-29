
package com.matchingengine.engine;

public enum OrderStatus {

    NEW,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED;

    public boolean isActive() {
        return this == NEW || this == PARTIALLY_FILLED;
    }
}
