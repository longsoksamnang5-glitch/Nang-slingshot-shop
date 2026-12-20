package com.example.demo.dto;

public record StockResult(String productName, int previousQuantity, int newQuantity, int minStockAlert) {

    public boolean outOfStock() {
        return newQuantity <= 0;
    }

    public boolean lowStock() {
        return newQuantity > 0 && newQuantity <= minStockAlert;
    }
}