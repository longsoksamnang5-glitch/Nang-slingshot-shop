package com.example.demo.service;

import com.example.demo.Entity.Payment;
import com.example.demo.dto.PaymentListItem;
import com.example.demo.dto.PaymentListResponse;
import com.example.demo.dto.PaymentTotals;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.Repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;

    public PaymentService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Transactional(readOnly = true)
    public PaymentListResponse search(String keyword, PaymentStatus status, PaymentMethod method,
                                      int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "id"));
        Page<Payment> payments = paymentRepository.searchPayments(
                keyword == null ? "" : keyword.trim(),
                status != null, status == null ? PaymentStatus.UNPAID : status,
                method != null, method == null ? PaymentMethod.CASH_ON_DELIVERY : method,
                pageable);

        Map<PaymentStatus, BigDecimal> totals = new EnumMap<>(PaymentStatus.class);
        for (Object[] row : paymentRepository.totalsByStatus()) {
            totals.put((PaymentStatus) row[0], row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1]);
        }
        return new PaymentListResponse(
                payments.getContent().stream().map(PaymentService::toItem).toList(),
                payments.getNumber(), payments.getSize(), payments.getTotalElements(),
                payments.getTotalPages(),
                new PaymentTotals(totals.getOrDefault(PaymentStatus.PAID, BigDecimal.ZERO),
                        totals.getOrDefault(PaymentStatus.UNPAID, BigDecimal.ZERO),
                        totals.getOrDefault(PaymentStatus.REFUNDED, BigDecimal.ZERO)));
    }

    private static PaymentListItem toItem(Payment payment) {
        return new PaymentListItem(payment.getId(), payment.getOrder().getId(),
                payment.getOrder().getOrderNumber(), payment.getOrder().getCustomer().getFullName(),
                payment.getMethod(), payment.getAmount(), payment.getStatus(), payment.getPaidAt());
    }
}
