
package com.matchingengine.service;

import com.matchingengine.pertsistence.OutboxEventEntity;
import com.matchingengine.pertsistence.repository.OutboxEventRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class OutboxClaimService {

    private final OutboxEventRepository repository;

    public OutboxClaimService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public List<OutboxEventEntity> claimBatch() {

        Instant leaseCutoff =
                Instant.now().minus(2, ChronoUnit.MINUTES);

        List<OutboxEventEntity> events =
                repository.claimNextBatch(leaseCutoff);

        events.forEach(OutboxEventEntity::markProcessing);

        repository.saveAll(events);

        return events;
    }
}
