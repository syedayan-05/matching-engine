
package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;
import com.matchingengine.pertsistence.repository.OutboxEventRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OutboxDeliveryService {

    private final OutboxEventRepository repository;

    public OutboxDeliveryService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void markPublished(UUID eventId) {

        OutboxEventEntity event = repository.findById(eventId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Outbox event not found: " + eventId
                        ));

        event.markPublished();
    }

    @Transactional
    public void markFailed(UUID eventId, String error) {

        OutboxEventEntity event = repository.findById(eventId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Outbox event not found: " + eventId
                        ));

        event.recordFailure(error);
    }
}
