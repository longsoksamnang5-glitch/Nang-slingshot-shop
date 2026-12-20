package com.example.demo.Repository;

import com.example.demo.dto.SaleItemRow;
import com.example.demo.Entity.OrderItem;
import com.example.demo.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @Query("select sum(i.unitCost * i.quantity) from OrderItem i where i.order.status in :statuses")
    BigDecimal sumCost(@Param("statuses") Collection<OrderStatus> statuses);

    boolean existsByProductId(Long productId);

    /** Items of the sale orders placed from rangeStart (inclusive) to rangeEnd (exclusive). */
    @Query("""
            select new com.example.demo.dto.SaleItemRow(o.createdAt, i.product.id, i.productName,
                                                       i.quantity, i.lineTotal, i.unitCost)
            from OrderItem i join i.order o
            where o.status in :statuses and o.createdAt >= :rangeStart and o.createdAt < :rangeEnd
            """)
    List<SaleItemRow> findSaleItemRows(@Param("statuses") Collection<OrderStatus> statuses,
                                       @Param("rangeStart") LocalDateTime rangeStart,
                                       @Param("rangeEnd") LocalDateTime rangeEnd);
}