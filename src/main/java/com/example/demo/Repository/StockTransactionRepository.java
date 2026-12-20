package com.example.demo.Repository;

import com.example.demo.Entity.StockTransaction;
import com.example.demo.enums.StockMovementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StockTransactionRepository extends JpaRepository<StockTransaction, Long> {

    @EntityGraph(attributePaths = "product")
    List<StockTransaction> findTop5ByOrderByCreatedAtDesc();

    List<StockTransaction> findByProductIdOrderByCreatedAtDesc(Long productId);

    @EntityGraph(attributePaths = {"product", "supplier", "order"})
    List<StockTransaction> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);

    boolean existsByProductId(Long productId);

    boolean existsBySupplierId(Long supplierId);

    /** productId 0 = all products, filterType false = all movement types. */
    @Query(value = """
            select t from StockTransaction t
            join fetch t.product
            left join fetch t.supplier
            left join fetch t.order
            where (:productId = 0 or t.product.id = :productId)
              and (:filterType = false or t.type = :type)
            """,
            countQuery = """
            select count(t) from StockTransaction t
            where (:productId = 0 or t.product.id = :productId)
              and (:filterType = false or t.type = :type)
            """)
    Page<StockTransaction> search(@Param("productId") long productId,
                                  @Param("filterType") boolean filterType,
                                  @Param("type") StockMovementType type,
                                  Pageable pageable);
}