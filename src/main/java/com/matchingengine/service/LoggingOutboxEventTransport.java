
package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingOutboxEventTransport
        implements OutboxEventTransport {

    private static final Logger log =
            LoggerFactory.getLogger(LoggingOutboxEventTransport.class);

    @Override
    public void publish(OutboxEventEntity event) {

        log.info(
                "DEV OUTBOX DELIVERY: eventId={}, type={}, payload={}",
                event.getEventId(),
                event.getEventType(),
                event.getPayload()
        );
    }
}
