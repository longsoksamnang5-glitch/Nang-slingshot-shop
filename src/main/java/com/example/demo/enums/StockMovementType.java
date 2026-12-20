package com.example.demo.enums;

public enum StockMovementType {
    STOCK_IN,          // new stock received from a supplier
    STOCK_OUT,         // manual reduction
    DAMAGED,           // manual reduction: damaged
    LOST,              // manual reduction: lost
    ORDER_DEDUCTION,   // automatic: order confirmed
    ORDER_RESTORE,     // automatic: order cancelled after deduction
    ADJUSTMENT         // correction
}