package com.example.demo.Controller;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.BidForm;
import com.example.demo.exception.AuctionException;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.BiddingService;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.WinnerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuctionPageControllerTest {

    private AuctionQueryService queryService;
    private AuctionService auctionService;
    private WinnerService winnerService;
    private BiddingService biddingService;
    private AuctionPageController controller;

    @BeforeEach
    void setUp() {
        queryService = mock(AuctionQueryService.class);
        auctionService = mock(AuctionService.class);
        winnerService = mock(WinnerService.class);
        biddingService = mock(BiddingService.class);
        controller = new AuctionPageController(queryService, auctionService, winnerService,
                biddingService, mock(AuctionOrderService.class), mock(CustomerOrderService.class),
                mock(CategoryRepository.class),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("Asia/Phnom_Penh")));
        ReflectionTestUtils.setField(controller, "extendWindowMinutes", 2);
        ReflectionTestUtils.setField(controller, "extendByMinutes", 2);
        ReflectionTestUtils.setField(controller, "paymentHours", 48);
    }

    @Test
    void auctionDetailIncludesSafeLoginReturnPathAndSynchronizesLifecycle() {
        when(queryService.publicDetail(42L)).thenReturn(null);
        when(queryService.customerBidState(42L, null))
                .thenReturn(new AuctionApiDtos.CustomerBidState(false, false, false));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.auctionDetail(42L, null, model);

        assertEquals("shop/auction-detail", view);
        assertEquals("/auctions/42", model.get("loginContinue"));
        assertEquals(2, model.get("extendWindowMinutes"));
        verify(auctionService).activateScheduledAuctionIfDue(42L);
        verify(winnerService).closeIfDue(42L);
        verify(winnerService).expireIfDue(42L);
    }

    @Test
    void bidSubmissionReturnsTheAuctionPageWithTheBusinessMessageOnFailure() {
        BidForm form = new BidForm();
        form.setAmount(new BigDecimal("25.00"));
        BindingResult bindingResult = mock(BindingResult.class);
        when(bindingResult.hasErrors()).thenReturn(false);
        doThrow(new AuctionException("The price has changed, please bid again"))
                .when(biddingService).placeManualBid(7L, "customer", form.getAmount());
        RedirectAttributes redirectAttributes = mock(RedirectAttributes.class);

        String result = controller.submitBid(7L, form, bindingResult,
                (Principal) () -> "customer", redirectAttributes);

        assertEquals("redirect:/auctions/7", result);
        verify(redirectAttributes).addFlashAttribute(
                "errorMessage", "The price has changed, please bid again");
    }
}
