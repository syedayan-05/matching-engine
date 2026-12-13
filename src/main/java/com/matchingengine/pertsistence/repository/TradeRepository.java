package com.matchingengine.pertsistence.repository;


import com.matchingengine.pertsistence.TradeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TradeRepository
        extends JpaRepository<TradeEntity, Long> {

    List<TradeEntity> findBySymbolOrderByTradeSequenceDesc(
            String symbol
    );
}
