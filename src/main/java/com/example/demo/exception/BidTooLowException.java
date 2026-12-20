package com.example.demo.exception;

import java.math.BigDecimal;

public class BidTooLowException extends AuctionException {

    private final BigDecimal minimumBid;

    public BidTooLowException(BigDecimal minimumBid) {
        super("The price has changed, please bid again. Minimum next bid is " + minimumBid);
        this.minimumBid = minimumBid;
    }

    public BigDecimal getMinimumBid() {
        return minimumBid;
    }
}
