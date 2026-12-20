package com.example.demo.service;

import com.example.demo.dto.*;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.OrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CustomerService {

    private static final int DETAIL_ORDER_LIMIT = 20;

    private record OrderStats(long count, LocalDateTime lastOrderAt, BigDecimal spent) {
        static final OrderStats EMPTY = new OrderStats(0, null, BigDecimal.ZERO);
    }

    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final ApplicationUserRepository userRepository;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository,
                           OrderRepository orderRepository,
                           ApplicationUserRepository userRepository,
                           AuditService auditService) {
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------- list

    @Transactional(readOnly = true)
    public Page<CustomerListItem> search(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        Pageable pageable = PageRequest.of(Math.max(page, 0), size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Customer> result = customerRepository.search(kw, pageable);

        Map<Long, OrderStats> stats = statsFor(result.getContent().stream().map(Customer::getId).toList());
        return result.map(c -> {
            OrderStats s = stats.getOrDefault(c.getId(), OrderStats.EMPTY);
            return new CustomerListItem(c.getId(), c.getFullName(), c.getPhone(), c.getEmail(),
                    c.getCreatedAt(), s.count(), s.spent(), s.lastOrderAt());
        });
    }

    // ----------------------------------------------------------------- detail

    @Transactional(readOnly = true)
    public CustomerDetail getDetail(Long id) {
        Customer c = find(id);
        OrderStats stats = statsFor(List.of(id)).getOrDefault(id, OrderStats.EMPTY);

        Page<Order> orders = orderRepository.findByCustomerId(id, PageRequest.of(0, DETAIL_ORDER_LIMIT,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        List<CustomerOrderRow> rows = orders.getContent().stream()
                .map(o -> new CustomerOrderRow(o.getId(), o.getOrderNumber(), o.getCreatedAt(),
                        o.getTotalAmount(), o.getStatus()))
                .toList();

        ApplicationUser account = userRepository.findByCustomerId(id).orElse(null);

        return new CustomerDetail(c.getId(), c.getFullName(), c.getPhone(), c.getEmail(), c.getAddress(),
                c.getCreatedAt(), stats.count(), stats.spent(), stats.lastOrderAt(),
                account == null ? null : account.getUsername(),
                account != null && account.isEnabled(),
                rows, orders.getTotalElements() > rows.size());
    }

    @Transactional(readOnly = true)
    public CustomerForm getForm(Long id) {
        Customer c = find(id);
        CustomerForm form = new CustomerForm();
        form.setFullName(c.getFullName());
        form.setPhone(c.getPhone());
        form.setEmail(c.getEmail());
        form.setAddress(c.getAddress());
        return form;
    }

    // ----------------------------------------------------------------- update

    @Transactional
    public void update(Long id, CustomerForm form, String username) {
        Customer c = find(id);
        c.setFullName(form.getFullName().trim());
        c.setPhone(form.getPhone().trim());
        c.setEmail(blankToNull(form.getEmail()));
        c.setAddress(blankToNull(form.getAddress()));
        customerRepository.save(c);

        // Keep the name on the login account in step with the profile
        userRepository.findByCustomerId(id).ifPresent(account -> {
            account.setFullName(c.getFullName());
            userRepository.save(account);
        });
        auditService.log(username, "CUSTOMER_UPDATED", "Customer", id, c.getFullName());
    }

    @Transactional
    public Customer create(CustomerForm form, String username) {
        Customer customer = new Customer();
        customer.setFullName(form.getFullName().trim());
        customer.setPhone(form.getPhone().trim());
        customer.setEmail(blankToNull(form.getEmail()));
        customer.setAddress(blankToNull(form.getAddress()));
        Customer saved = customerRepository.save(customer);
        auditService.log(username, "CUSTOMER_CREATED", "Customer", saved.getId(), saved.getFullName());
        return saved;
    }

    @Transactional
    public void delete(Long id, String username) {
        Customer customer = find(id);
        if (orderRepository.countByCustomerId(id) > 0) {
            throw new BusinessException("This customer cannot be deleted because they have orders.");
        }
        if (userRepository.existsByCustomerId(id)) {
            throw new BusinessException("This customer cannot be deleted because they have an online account.");
        }
        customerRepository.delete(customer);
        auditService.log(username, "CUSTOMER_DELETED", "Customer", id, customer.getFullName());
    }

    @Transactional(readOnly = true)
    public boolean canDelete(Long id) {
        return orderRepository.countByCustomerId(id) == 0
                && !userRepository.existsByCustomerId(id);
    }

    // ---------------------------------------------------------------- helpers

    private Customer find(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Customer not found"));
    }

    private Map<Long, OrderStats> statsFor(List<Long> ids) {
        Map<Long, OrderStats> stats = new HashMap<>();
        if (ids.isEmpty()) {
            return stats;
        }
        Map<Long, BigDecimal> spent = new HashMap<>();
        for (Object[] row : orderRepository.spentByCustomerIds(ids, ReportService.SALE_STATUSES)) {
            spent.put((Long) row[0], (BigDecimal) row[1]);
        }
        for (Object[] row : orderRepository.orderStatsByCustomerIds(ids)) {
            Long customerId = (Long) row[0];
            stats.put(customerId, new OrderStats(((Number) row[1]).longValue(),
                    (LocalDateTime) row[2], spent.getOrDefault(customerId, BigDecimal.ZERO)));
        }
        return stats;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}