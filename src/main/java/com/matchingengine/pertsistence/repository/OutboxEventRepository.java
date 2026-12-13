
package com.matchingengine.pertsistence.repository;

import com.matchingengine.pertsistence.OutboxEventEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository
        extends JpaRepository<OutboxEventEntity, UUID> {





        @Query(value = """
            SELECT *
            FROM outbox_events
            WHERE status = 'PENDING'
               OR (
                    status = 'PROCESSING'
                    AND claimed_at <= :leaseCutoff
               )
            ORDER BY created_at ASC
            LIMIT 100
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
        List<OutboxEventEntity> claimNextBatch(
                @Param("leaseCutoff") Instant leaseCutoff
        );


}
