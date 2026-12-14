
package com.matchingengine.pertsistence.repository;

import com.matchingengine.pertsistence.TradeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TradeRepository
        extends JpaRepository<TradeEntity, Long> {

    List<TradeEntity> findBySymbolOrderByTradeSequenceDesc(
            String symbol
    );

    @Query("""
            SELECT COALESCE(MAX(t.tradeSequence), 0)
            FROM TradeEntity t
            WHERE t.symbol = :symbol
            """)
    long findMaxTradeSequenceBySymbol(
            @Param("symbol") String symbol
    );
}
