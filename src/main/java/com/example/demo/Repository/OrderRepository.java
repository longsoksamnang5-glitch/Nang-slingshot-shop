package com.example.demo.Repository;

import com.example.demo.dto.SaleRow;
import com.example.demo.Entity.Order;
import com.example.demo.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    boolean existsByOrderNumber(String orderNumber);

    @Query("select sum(o.totalAmount) from Order o where o.status in :statuses")
    BigDecimal sumRevenue(@Param("statuses") Collection<OrderStatus> statuses);

    @EntityGraph(attributePaths = "customer")
    List<Order> findTop5ByOrderByCreatedAtDesc();

    /** Loads the order and locks its row until the transaction ends. Used for every status change. */
    @Query(value = "select o.* from orders o where o.id = :id for update", nativeQuery = true)
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"customer", "items"})
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findDetailById(@Param("id") Long id);

    /** keyword "" = no keyword filter, filterStatus false = all statuses. */
    @Query(value = """
            select o from Order o join fetch o.customer c
            where (:keyword = '' or lower(o.orderNumber) like lower(concat('%', :keyword, '%'))
                                 or lower(c.fullName) like lower(concat('%', :keyword, '%'))
                                 or c.phone like concat('%', :keyword, '%'))
              and (:filterStatus = false or o.status = :status)
            """,
            countQuery = """
            select count(o) from Order o join o.customer c
            where (:keyword = '' or lower(o.orderNumber) like lower(concat('%', :keyword, '%'))
                                 or lower(c.fullName) like lower(concat('%', :keyword, '%'))
                                 or c.phone like concat('%', :keyword, '%'))
              and (:filterStatus = false or o.status = :status)
            """)
    Page<Order> search(@Param("keyword") String keyword,
                       @Param("filterStatus") boolean filterStatus,
                       @Param("status") OrderStatus status,
                       Pageable pageable);

    // ------------------------------------------------------ customer side (Step 10)

    Page<Order> findByCustomerId(Long customerId, Pageable pageable);

    long countByCustomerId(Long customerId);

    Page<Order> findByCustomerIdAndStatus(Long customerId, OrderStatus status, Pageable pageable);

    /** Only the id, so the order is not loaded (and not cached) before it is locked. */
    @Query("select o.id from Order o where o.orderNumber = :orderNumber and o.customer.id = :customerId")
    Optional<Long> findIdByOrderNumberAndCustomerId(@Param("orderNumber") String orderNumber,
                                                    @Param("customerId") Long customerId);

    @EntityGraph(attributePaths = {"customer", "items"})
    Optional<Order> findByOrderNumberAndCustomerId(String orderNumber, Long customerId);

    // ------------------------------------------------------------ reports (Step 11)

    /** Sale orders placed from rangeStart (inclusive) to rangeEnd (exclusive). */
    @Query("""
            select new com.example.demo.dto.SaleRow(o.createdAt, o.totalAmount)
            from Order o
            where o.status in :statuses and o.createdAt >= :rangeStart and o.createdAt < :rangeEnd
            """)
    List<SaleRow> findSaleRows(@Param("statuses") Collection<OrderStatus> statuses,
                               @Param("rangeStart") LocalDateTime rangeStart,
                               @Param("rangeEnd") LocalDateTime rangeEnd);

    @EntityGraph(attributePaths = {"customer", "items"})
    @Query("""
            select distinct o from Order o
            where o.status in :statuses and o.createdAt >= :rangeStart and o.createdAt < :rangeEnd
            order by o.createdAt, o.id
            """)
    List<Order> findDailyReportOrders(@Param("statuses") Collection<OrderStatus> statuses,
                                      @Param("rangeStart") LocalDateTime rangeStart,
                                      @Param("rangeEnd") LocalDateTime rangeEnd);

    /** Rows of [OrderStatus, count] for all orders placed in the range. */
    @Query("""
            select o.status, count(o) from Order o
            where o.createdAt >= :rangeStart and o.createdAt < :rangeEnd
            group by o.status
            """)
    List<Object[]> countByStatusBetween(@Param("rangeStart") LocalDateTime rangeStart,
                                        @Param("rangeEnd") LocalDateTime rangeEnd);

    // ----------------------------------------------------------- customers (Step 12)

    /** Rows of [customerId, number of orders, date of the last order]. */
    @Query("""
            select o.customer.id, count(o), max(o.createdAt)
            from Order o
            where o.customer.id in :ids
            group by o.customer.id
            """)
    List<Object[]> orderStatsByCustomerIds(@Param("ids") Collection<Long> ids);

    /** Rows of [customerId, amount spent], counting sale orders only. */
    @Query("""
            select o.customer.id, sum(o.totalAmount)
            from Order o
            where o.customer.id in :ids and o.status in :statuses
            group by o.customer.id
            """)
    List<Object[]> spentByCustomerIds(@Param("ids") Collection<Long> ids,
                                      @Param("statuses") Collection<OrderStatus> statuses);
}