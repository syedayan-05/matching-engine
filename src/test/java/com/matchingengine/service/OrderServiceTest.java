
package com.matchingengine.service;

import com.matchingengine.api.dto.OrderRequest;
import com.matchingengine.api.dto.OrderResponse;
import com.matchingengine.engine.*;
import com.matchingengine.pertsistence.OrderEntity;
import com.matchingengine.pertsistence.repository.OrderRepository;
import com.matchingengine.pertsistence.repository.OutboxEventRepository;
import com.matchingengine.pertsistence.repository.TradeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class OrderServiceTest {

    private OrderRepository orderRepository;
    private TradeRepository tradeRepository;
    private OrderService orderService;
    private BookSnapshot bookSnapshot;
    private ObjectMapper objectMapper;
    private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void setUp() {

        orderRepository = mock(OrderRepository.class);
        tradeRepository = mock(TradeRepository.class);
        objectMapper = mock(ObjectMapper.class);
        outboxEventRepository = mock(OutboxEventRepository.class);

        try {
            when(objectMapper.writeValueAsString(any()))
                    .thenReturn("{}");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        orderService = new OrderService(
                orderRepository,
                tradeRepository,
                objectMapper,
                outboxEventRepository
        );
    }

    @Test
    void shouldPersistNewLimitOrder() {

        OrderRequest request = new OrderRequest(
                "BUY-1",
                "RELIANCE",
                Side.BUY,
                OrderType.LIMIT,
                100L,
                10
        );

        OrderResponse response =
                orderService.submitOrder(request);

        assertEquals("BUY-1", response.orderId());
        assertEquals("NEW", response.status());
        assertEquals(10, response.remainingQuantity());

        verify(orderRepository).save(any(OrderEntity.class));
        verify(tradeRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldUpdateRestingOrderAndPersistTrade() {

        OrderRequest sellRequest = new OrderRequest(
                "SELL-1",
                "RELIANCE",
                Side.SELL,
                OrderType.LIMIT,
                100L,
                10
        );

        orderService.submitOrder(sellRequest);

        OrderEntity restingEntity = mock(OrderEntity.class);

        when(orderRepository.findBySymbolAndOrderId(
                "RELIANCE",
                "SELL-1"
        )).thenReturn(Optional.of(restingEntity));

        OrderRequest buyRequest = new OrderRequest(
                "BUY-1",
                "RELIANCE",
                Side.BUY,
                OrderType.LIMIT,
                100L,
                4
        );

        OrderResponse response =
                orderService.submitOrder(buyRequest);

        assertEquals("FILLED", response.status());
        assertEquals(4, response.filledQuantity());

        verify(restingEntity).applyFill(4);
        verify(orderRepository).save(restingEntity);
        verify(tradeRepository).saveAll(anyList());
    }

    @Test
    void shouldRejectDuplicatePersistedOrderId() {

        when(orderRepository.existsBySymbolAndOrderId(
                "RELIANCE",
                "DUP-1"
        )).thenReturn(true);

        OrderRequest request = new OrderRequest(
                "DUP-1",
                "RELIANCE",
                Side.BUY,
                OrderType.LIMIT,
                100L,
                5
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> orderService.submitOrder(request)
        );

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldCancelRestingOrderAndUpdateDatabase() {

        OrderRequest request = new OrderRequest(
                "SELL-1",
                "RELIANCE",
                Side.SELL,
                OrderType.LIMIT,
                100L,
                10
        );

        orderService.submitOrder(request);

        OrderEntity entity = mock(OrderEntity.class);

        when(orderRepository.findBySymbolAndOrderId(
                "RELIANCE",
                "SELL-1"
        )).thenReturn(Optional.of(entity));

        Optional<Order> cancelled =
                orderService.cancelOrder("RELIANCE", "SELL-1");

        assertTrue(cancelled.isPresent());
        assertEquals(
                OrderStatus.CANCELLED,
                cancelled.get().getStatus()
        );

        verify(entity).setStatus(OrderStatus.CANCELLED);
        verify(orderRepository).save(entity);
    }

    @Test
    void shouldReturnOrderBookSnapshot() {

        OrderRequest request = new OrderRequest(
                "BUY-1",
                "RELIANCE",
                Side.BUY,
                OrderType.LIMIT,
                100L,
                10
        );

        orderService.submitOrder(request);

        var response =
                orderService.getOrderBook("RELIANCE", 5);

        assertEquals("RELIANCE", response.symbol());
        assertEquals(1, response.bids().size());
        assertEquals(100, response.bids().get(0).priceTicks());
        assertEquals(10, response.bids().get(0).totalQuantity());
    }


    @Test
    void shouldRestoreInMemoryStateAfterDatabaseSaveFailure() {

        OrderRequest request = new OrderRequest(
                "BUY-FAIL-1",
                "RELIANCE",
                Side.BUY,
                OrderType.LIMIT,
                100L,
                10
        );

        when(orderRepository.existsBySymbolAndOrderId(
                "RELIANCE",
                "BUY-FAIL-1"
        )).thenReturn(false);

        when(orderRepository.save(any(OrderEntity.class)))
                .thenThrow(new RuntimeException("Simulated database failure"));

        assertThrows(
                RuntimeException.class,
                () -> orderService.submitOrder(request)
        );

        var book = orderService.getOrderBook("RELIANCE", 5);

        assertEquals("RELIANCE", book.symbol());
        assertTrue(book.bids().isEmpty());
        assertTrue(book.asks().isEmpty());
    }
}
