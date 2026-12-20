package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

/** A button on the order page: change the order to this status. */
public record OrderAction(OrderStatus status, String label, boolean danger, String confirmText) {
}