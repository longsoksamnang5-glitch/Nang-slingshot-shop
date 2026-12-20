package com.example.demo.exception;

public class AuctionNotActiveException extends AuctionException {
    public AuctionNotActiveException(String message) {
        super(message);
    }
}
