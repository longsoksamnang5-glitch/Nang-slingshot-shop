package com.example.demo.api;

import com.example.demo.exception.AuctionException;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice(basePackages = "com.example.demo.Controller")
public class AuctionExceptionAdvice {

    public record AuctionError(String timestamp, int status, String error, String message) {}

    @ExceptionHandler(AuctionException.class)
    public ResponseEntity<AuctionError> auctionError(AuctionException exception) {
        HttpStatus status = exception instanceof AuctionNotFoundException
                ? HttpStatus.NOT_FOUND
                : exception instanceof UnauthorizedAuctionActionException
                ? HttpStatus.FORBIDDEN
                : exception instanceof com.example.demo.exception.AuctionNotActiveException
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(new AuctionError(
                Instant.now().toString(), status.value(), status.getReasonPhrase(), exception.getMessage()));
    }
}
