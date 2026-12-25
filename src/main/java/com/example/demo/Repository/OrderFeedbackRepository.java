package com.example.demo.Repository;

import com.example.demo.Entity.OrderFeedback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderFeedbackRepository extends JpaRepository<OrderFeedback, Long> {

    Optional<OrderFeedback> findByOrderId(Long orderId);

    boolean existsByOrderId(Long orderId);

    long countByUnreadTrue();

    @Query("select avg(f.stars) from OrderFeedback f")
    Double averageStars();

    Page<OrderFeedback> findByStars(int stars, Pageable pageable);

    @Query(value = """
            select f from OrderFeedback f
            join fetch f.order o
            join fetch f.customer c
            where (:stars = 0 or f.stars = :stars)
              and (:keyword = '' or lower(o.orderNumber) like lower(concat('%', :keyword, '%'))
                                 or lower(c.fullName) like lower(concat('%', :keyword, '%')))
            """)
    Page<OrderFeedback> search(@Param("keyword") String keyword,
                               @Param("stars") int stars,
                               Pageable pageable);
}
