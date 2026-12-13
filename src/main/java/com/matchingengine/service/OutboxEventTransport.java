
package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;

public interface OutboxEventTransport {

    void publish(OutboxEventEntity event) throws Exception;
}
