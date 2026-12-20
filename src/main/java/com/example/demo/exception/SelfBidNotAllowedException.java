package com.example.demo.exception;

public class SelfBidNotAllowedException extends AuctionException {
    public SelfBidNotAllowedException() {
        super("You are already the highest bidder");
    }
}
