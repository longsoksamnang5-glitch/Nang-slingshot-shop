package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.dto.CustomerListItem;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ApplicationUserRepository userRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void searchIncludesOrderCountAndSaleTotalForEachCustomer() {
        Customer customer = new Customer();
        customer.setId(12L);
        customer.setFullName("Mara Sok");
        customer.setPhone("012345678");
        customer.setEmail("mara@example.com");

        LocalDateTime lastOrderAt = LocalDateTime.of(2026, 12, 1, 10, 30);
        when(customerRepository.search(eq("Mara"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customer)));
        when(orderRepository.spentByCustomerIds(List.of(12L), ReportService.SALE_STATUSES))
                .thenReturn(List.<Object[]>of(new Object[]{12L, new BigDecimal("125.50")}));
        when(orderRepository.orderStatsByCustomerIds(List.of(12L)))
                .thenReturn(List.<Object[]>of(new Object[]{12L, 3L, lastOrderAt}));

        Page<CustomerListItem> result = customerService.search("  Mara  ", 0, 15);

        assertEquals(1, result.getTotalElements());
        assertEquals("Mara Sok", result.getContent().get(0).fullName());
        assertEquals(3L, result.getContent().get(0).orderCount());
        assertEquals(0, new BigDecimal("125.50").compareTo(result.getContent().get(0).totalSpent()));
        assertEquals(lastOrderAt, result.getContent().get(0).lastOrderAt());
        verify(orderRepository).spentByCustomerIds(List.of(12L), ReportService.SALE_STATUSES);
    }

    @Test
    void customerWithOrdersCannotBeDeleted() {
        Customer customer = customer(12L);
        when(customerRepository.findById(12L)).thenReturn(java.util.Optional.of(customer));
        when(orderRepository.countByCustomerId(12L)).thenReturn(1L);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> customerService.delete(12L, "admin"));

        assertEquals("This customer cannot be deleted because they have orders.", exception.getMessage());
        verify(customerRepository, never()).delete(customer);
        verify(auditService, never()).log(any(), any(), any(), any(), any());
    }

    @Test
    void customerWithOnlineAccountCannotBeDeleted() {
        Customer customer = customer(13L);
        when(customerRepository.findById(13L)).thenReturn(java.util.Optional.of(customer));
        when(orderRepository.countByCustomerId(13L)).thenReturn(0L);
        when(userRepository.existsByCustomerId(13L)).thenReturn(true);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> customerService.delete(13L, "admin"));

        assertEquals("This customer cannot be deleted because they have an online account.", exception.getMessage());
        verify(customerRepository, never()).delete(customer);
        verify(auditService, never()).log(any(), any(), any(), any(), any());
    }

    @Test
    void customerWithoutOrdersOrAccountIsDeletedAndAudited() {
        Customer customer = customer(14L);
        when(customerRepository.findById(14L)).thenReturn(java.util.Optional.of(customer));
        when(orderRepository.countByCustomerId(14L)).thenReturn(0L);
        when(userRepository.existsByCustomerId(14L)).thenReturn(false);

        customerService.delete(14L, "admin");

        verify(customerRepository).delete(customer);
        verify(auditService).log("admin", "CUSTOMER_DELETED", "Customer", 14L, customer.getFullName());
    }

    private static Customer customer(Long id) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setFullName("Test Customer");
        customer.setPhone("012345678");
        return customer;
    }
}
