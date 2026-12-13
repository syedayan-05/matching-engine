
package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OutboxPublisherService {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxClaimService claimService;
    private final OutboxDeliveryService deliveryService;
    private final OutboxEventTransport transport;

    public OutboxPublisherService(
            OutboxClaimService claimService,
            OutboxDeliveryService deliveryService,
            OutboxEventTransport transport
    ) {
        this.claimService = claimService;
        this.deliveryService = deliveryService;
        this.transport = transport;
    }

    @Scheduled(fixedDelay = 5000)
    public void publishPendingEvents() {

        List<OutboxEventEntity> events =
                claimService.claimBatch();

        for (OutboxEventEntity event : events) {

            try {
                transport.publish(event);

                deliveryService.markPublished(event.getEventId());

                log.info(
                        "Outbox delivery completed: {}",
                        event.getEventId()
                );

            } catch (Exception exception) {

                String error = exception.getMessage();

                if (error == null || error.isBlank()) {
                    error = exception.getClass().getSimpleName();
                }

                try {
                    deliveryService.markFailed(
                            event.getEventId(),
                            error
                    );
                } catch (Exception statusException) {
                    log.error(
                            "Could not update outbox status: {}",
                            event.getEventId(),
                            statusException
                    );
                }

                log.error(
                        "Outbox delivery failed: {}",
                        event.getEventId(),
                        exception
                );
            }
        }
    }
}
