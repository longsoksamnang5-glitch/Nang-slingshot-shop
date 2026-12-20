package com.example.demo.exception;

public class WinnerDeadlineExpiredException extends AuctionException {
    public WinnerDeadlineExpiredException() {
        super("The winner payment deadline has expired");
    }
}
