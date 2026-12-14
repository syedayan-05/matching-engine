
package com.matchingengine.pertsistence.repository;

import com.matchingengine.pertsistence.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderRepository
        extends JpaRepository<OrderEntity, Long> {

    Optional<OrderEntity> findBySymbolAndOrderId(
            String symbol,
            String orderId
    );

    boolean existsBySymbolAndOrderId(
            String symbol,
            String orderId
    );

    List<OrderEntity> findBySymbolOrderBySequenceAscCreatedAtAscIdAsc(
            String symbol
    );
}
