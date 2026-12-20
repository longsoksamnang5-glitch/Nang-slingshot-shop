package com.example.demo.exception;

/** A rule of the shop was broken (duplicate SKU, category still in use, and so on). */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}