package com.example.demo.Repository;

import com.example.demo.Entity.Payment;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findFirstByOrderIdOrderByIdAsc(Long orderId);

    @EntityGraph(attributePaths = {"order", "order.customer"})
    @Query("""
            select p from Payment p
            where (:keyword = ''
                   or lower(p.order.orderNumber) like lower(concat('%', :keyword, '%'))
                   or lower(p.order.customer.fullName) like lower(concat('%', :keyword, '%')))
              and (:filterStatus = false or p.status = :status)
              and (:filterMethod = false or p.method = :method)
            """)
    Page<Payment> searchPayments(@Param("keyword") String keyword,
                                 @Param("filterStatus") boolean filterStatus,
                                 @Param("status") PaymentStatus status,
                                 @Param("filterMethod") boolean filterMethod,
                                 @Param("method") PaymentMethod method,
                                 Pageable pageable);

    @Query("select p.status, sum(p.amount) from Payment p group by p.status")
    List<Object[]> totalsByStatus();

    @Query("select sum(p.amount) from Payment p where p.status = :status")
    BigDecimal sumByStatus(@Param("status") PaymentStatus status);

    @Query("""
            select sum(p.amount) from Payment p
            where p.status = com.example.demo.enums.PaymentStatus.PAID
              and p.order.status in :statuses
            """)
    BigDecimal sumCollectedForOrdersInStatuses(@Param("statuses") Collection<OrderStatus> statuses);

    @Query("""
            select sum(p.amount) from Payment p
            where p.status = :status
              and p.paidAt >= :rangeStart and p.paidAt < :rangeEnd
            """)
    BigDecimal sumPaidBetween(@Param("status") PaymentStatus status,
                              @Param("rangeStart") LocalDateTime rangeStart,
                              @Param("rangeEnd") LocalDateTime rangeEnd);

    /** Rows of [orderId, PaymentStatus]. */
    @Query("select p.order.id, p.status from Payment p where p.order.id in :ids")
    List<Object[]> findStatusesByOrderIds(@Param("ids") Collection<Long> ids);
}