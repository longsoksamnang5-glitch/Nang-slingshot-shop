package com.example.demo.exception;

public class UnauthorizedAuctionActionException extends AuctionException {
    public UnauthorizedAuctionActionException(String message) {
        super(message);
    }
}
