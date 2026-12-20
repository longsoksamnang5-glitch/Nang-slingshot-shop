package com.example.demo.api;

import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.BiddingService;
import com.example.demo.service.WinnerService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class AuctionApiControllerTest {

    @Test
    void liveEndpointReturnsOnlyPublicAuctionAndMaskedBidFields() {
        AuctionQueryService queryService = mock(AuctionQueryService.class);
        AuctionApiController controller = new AuctionApiController(
                queryService, mock(AuctionService.class), mock(WinnerService.class),
                mock(BiddingService.class), mock(AuctionOrderService.class));
        AuctionApiDtos.AuctionLive expected = new AuctionApiDtos.AuctionLive(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"),
                com.example.demo.enums.AuctionStatus.ACTIVE,
                new BigDecimal("20.00"), new BigDecimal("21.00"), 2,
                List.of(new AuctionApiDtos.PublicBid(new BigDecimal("20.00"),
                        LocalDateTime.parse("2026-01-01T06:00:00"), "M***a")));
        when(queryService.live(9L)).thenReturn(expected);

        AuctionApiDtos.AuctionLive actual = controller.live(9L);

        assertEquals(expected, actual);
        assertEquals("M***a", actual.newestBids().get(0).bidderName());
        List<String> fields = java.util.Arrays.stream(actual.getClass().getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName).toList();
        assertFalse(fields.contains("reservePrice"));
        assertFalse(fields.contains("bidderId"));
        assertFalse(fields.contains("phone"));
    }
}
