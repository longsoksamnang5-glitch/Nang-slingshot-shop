package com.example.demo.dto;

import java.util.List;

public record PaymentListResponse(List<PaymentListItem> content, int page, int size,
                                  long totalElements, int totalPages, PaymentTotals totals) {
}
