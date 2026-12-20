package com.example.demo.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AuctionScheduledJobs {

    private final AuctionService auctionService;
    private final WinnerService winnerService;

    public AuctionScheduledJobs(AuctionService auctionService, WinnerService winnerService) {
        this.auctionService = auctionService;
        this.winnerService = winnerService;
    }

    @Scheduled(fixedDelayString = "${app.auction.scheduler-delay-ms:30000}")
    public void activateScheduledAuctions() {
        auctionService.activateDueScheduledAuctions();
    }

    @Scheduled(fixedDelayString = "${app.auction.scheduler-delay-ms:30000}")
    public void closeExpiredAuctions() {
        winnerService.closeDueAuctions();
    }

    @Scheduled(fixedDelayString = "${app.auction.scheduler-delay-ms:30000}")
    public void expireWinners() {
        winnerService.expireDueWinners();
    }
}
