
package com.matchingengine.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MatchingEngineTest {

    @Test
    void shouldMatchBuyOrderWithExistingSellOrder() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order sellOrder = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 100, 10
        );
        engine.submit(sellOrder);

        Order buyOrder = Order.limit(
                "BUY-1", "RELIANCE", Side.BUY, 105, 10
        );

        MatchResult result = engine.submit(buyOrder);

        assertEquals(OrderStatus.FILLED, result.status());
        assertEquals(10, result.filledQuantity());
        assertEquals(0, result.remainingQuantity());
        assertEquals(1, result.trades().size());
        assertEquals(100, result.trades().get(0).priceTicks());
        assertEquals(0, engine.restingOrderCount());
    }

    @Test
    void shouldFollowFifoPriorityAtSamePrice() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order firstSell = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 100, 5
        );
        Order secondSell = Order.limit(
                "SELL-2", "RELIANCE", Side.SELL, 100, 5
        );

        engine.submit(firstSell);
        engine.submit(secondSell);

        Order buyOrder = Order.limit(
                "BUY-1", "RELIANCE", Side.BUY, 100, 7
        );

        MatchResult result = engine.submit(buyOrder);

        assertEquals(2, result.trades().size());
        assertEquals("SELL-1", result.trades().get(0).sellOrderId());
        assertEquals("SELL-2", result.trades().get(1).sellOrderId());
        assertEquals(5, result.trades().get(0).quantity());
        assertEquals(2, result.trades().get(1).quantity());
        assertEquals(3, secondSell.getRemainingQuantity());
        assertEquals(OrderStatus.PARTIALLY_FILLED, secondSell.getStatus());
    }

    @Test
    void shouldHandlePartialFillCorrectly() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order sellOrder = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 100, 10
        );
        engine.submit(sellOrder);

        Order buyOrder = Order.limit(
                "BUY-1", "RELIANCE", Side.BUY, 105, 4
        );

        MatchResult result = engine.submit(buyOrder);

        assertEquals(OrderStatus.FILLED, result.status());
        assertEquals(4, result.filledQuantity());
        assertEquals(6, sellOrder.getRemainingQuantity());
        assertEquals(OrderStatus.PARTIALLY_FILLED, sellOrder.getStatus());
        assertEquals(1, engine.restingOrderCount());
    }

    @Test
    void shouldCancelUnfilledQuantityOfMarketOrder() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order sellOrder = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 100, 2
        );
        engine.submit(sellOrder);

        Order marketBuy = Order.market(
                "BUY-1", "RELIANCE", Side.BUY, 5
        );

        MatchResult result = engine.submit(marketBuy);

        assertEquals(OrderStatus.PARTIALLY_FILLED_CANCELLED, result.status());
        assertEquals(2, result.filledQuantity());
        assertEquals(3, result.remainingQuantity());
        assertEquals(0, engine.restingOrderCount());
    }

    @Test
    void shouldCancelMarketOrderWhenNothingCanBeFilled(){
        MatchingEngine engine = new MatchingEngine("RELIANCE");
        Order marketBuy = Order.market("BUY-EMPTY","RELIANCE",Side.BUY,5);
        MatchResult result = engine.submit(marketBuy);
        assertEquals(OrderStatus.CANCELLED,result.status());
        assertEquals(0, result.filledQuantity());
        assertEquals(5, result.remainingQuantity());
        assertEquals(0, engine.restingOrderCount());
    }

    @Test
    void shouldKeepNonMatchingOrdersInOrderBookAndCreateSnapshot() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order sellOrder = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 110, 10
        );
        Order buyOrder = Order.limit(
                "BUY-1", "RELIANCE", Side.BUY, 100, 5
        );

        engine.submit(sellOrder);
        engine.submit(buyOrder);

        assertEquals(2, engine.restingOrderCount());
        assertEquals(100, engine.bestBid().orElseThrow());
        assertEquals(110, engine.bestAsk().orElseThrow());

        BookSnapshot snapshot = engine.snapshot(5);

        assertEquals("RELIANCE", snapshot.symbol());
        assertEquals(1, snapshot.bids().size());
        assertEquals(1, snapshot.asks().size());
        assertEquals(100, snapshot.bids().get(0).priceTicks());
        assertEquals(110, snapshot.asks().get(0).priceTicks());
    }

    @Test
    void shouldRejectDuplicateOrderIdEvenAfterPreviousOrderIsFilled(){
        MatchingEngine engine = new MatchingEngine("TCS");

        Order sellOrder = Order.limit(
                "SELL-1","TCS",Side.SELL,100,5
        );
        engine.submit(sellOrder);

        Order firstBuyOrder = Order.limit(
                "BUY-1","TCS",Side.BUY,100,5
        );

        MatchResult firstResult = engine.submit(firstBuyOrder);

        assertEquals(OrderStatus.FILLED,firstResult.status());

        Order duplicateBuyOrder = Order.limit(
                "BUY-1","TCS",Side.BUY,100,1
        );

        assertThrows(IllegalArgumentException.class,()->engine.submit(duplicateBuyOrder));
    }


    @Test
    void shouldRejectOrderWithDifferentSymbol() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order tataOrder = Order.limit(
                "TATA-1", "TATA", Side.BUY, 100, 5
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.submit(tataOrder)
        );

        assertEquals(0, engine.restingOrderCount());
    }


    @Test
    void shouldCancelRestingOrderAndRemoveItFromOrderBook() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order sellOrder = Order.limit(
                "SELL-1", "RELIANCE", Side.SELL, 100, 10
        );

        engine.submit(sellOrder);

        assertEquals(1, engine.restingOrderCount());
        assertTrue(engine.bestAsk().isPresent());

        Order cancelledOrder = engine.cancel("SELL-1")
                .orElseThrow();

        assertEquals(OrderStatus.CANCELLED, cancelledOrder.getStatus());
        assertEquals(10, cancelledOrder.getRemainingQuantity());

        assertEquals(0, engine.restingOrderCount());
        assertTrue(engine.bestAsk().isEmpty());
    }


    @Test
    void shouldMatchBestPricedSellOrderFirst() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        Order expensiveSell = Order.limit(
                "SELL-105", "RELIANCE", Side.SELL, 105, 5
        );

        Order cheaperSell = Order.limit(
                "SELL-100", "RELIANCE", Side.SELL, 100, 5
        );

        engine.submit(expensiveSell);
        engine.submit(cheaperSell);

        Order buyOrder = Order.limit(
                "BUY-1", "RELIANCE", Side.BUY, 110, 5
        );

        MatchResult result = engine.submit(buyOrder);

        assertEquals(1, result.trades().size());
        assertEquals("SELL-100", result.trades().get(0).sellOrderId());
        assertEquals(100, result.trades().get(0).priceTicks());

        assertEquals(1, engine.restingOrderCount());
        assertEquals(105, engine.bestAsk().orElseThrow());
    }

    @Test
    void shouldHandleEmptyOrderBookCorrectly(){
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        assertTrue(engine.bestBid().isEmpty());
        assertTrue(engine.bestAsk().isEmpty());
        assertEquals(0,engine.restingOrderCount());

        BookSnapshot snapshot  =  engine.snapshot(5);

        assertEquals("RELIANCE",snapshot.symbol());
        assertTrue(snapshot.bids().isEmpty());
        assertTrue(snapshot.asks().isEmpty());
    }

    @Test
    void shouldPreventModificationOfSnapshotList(){
        MatchingEngine engine = new MatchingEngine("RELIANCE");
        Order sellOrder = Order.limit(
                "SELL-1","RELIANCE",Side.SELL,110,10);
        engine.submit(sellOrder);
        BookSnapshot snapshot= engine.snapshot(5);
        assertThrows(UnsupportedOperationException.class,()-> snapshot.asks().clear());
        assertThrows(UnsupportedOperationException.class,()-> snapshot.bids().add(new BookLevel(100,5,1)));

    }

    @Test
    void shouldRejectInvalidSnapshotDepth() {
        MatchingEngine engine = new MatchingEngine("RELIANCE");

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.snapshot(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.snapshot(-1)
        );
    }

}

