package com.example.demo.Repository;

import com.example.demo.Entity.Auction;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.AuctionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Auction a where a.id = :id")
    Optional<Auction> findByIdForUpdate(@Param("id") Long id);

    List<Auction> findByProductIdAndStatusIn(Long productId, Collection<AuctionStatus> statuses);

    @EntityGraph(attributePaths = {"product", "product.category", "product.images"})
    Page<Auction> findByStatus(AuctionStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"product", "product.category", "product.images"})
    Optional<Auction> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"product", "product.category"})
    @Query(value = """
            select a from Auction a join a.product p
            where (
                    (:tab = 'LIVE' and a.status in
                        (com.example.demo.enums.AuctionStatus.ACTIVE, com.example.demo.enums.AuctionStatus.SCHEDULED)
                        and a.startTime <= :now and a.endTime > :now)
                 or (:tab = 'UPCOMING' and a.status = com.example.demo.enums.AuctionStatus.SCHEDULED
                        and a.startTime > :now)
                 or (:tab = 'ENDED' and a.status = com.example.demo.enums.AuctionStatus.ENDED
                        and a.endTime >= :since and a.endTime <= :now)
            )
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:grade is null or exists (
                    select d.id from ProductListingDetails d
                    where d.product.id = p.id and d.conditionGrade = :grade))
              and (:minPrice is null or a.currentPrice >= :minPrice)
              and (:maxPrice is null or a.currentPrice <= :maxPrice)
            """,
            countQuery = """
            select count(a) from Auction a join a.product p
            where (
                    (:tab = 'LIVE' and a.status in
                        (com.example.demo.enums.AuctionStatus.ACTIVE, com.example.demo.enums.AuctionStatus.SCHEDULED)
                        and a.startTime <= :now and a.endTime > :now)
                 or (:tab = 'UPCOMING' and a.status = com.example.demo.enums.AuctionStatus.SCHEDULED
                        and a.startTime > :now)
                 or (:tab = 'ENDED' and a.status = com.example.demo.enums.AuctionStatus.ENDED
                        and a.endTime >= :since and a.endTime <= :now)
            )
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:grade is null or exists (
                    select d.id from ProductListingDetails d
                    where d.product.id = p.id and d.conditionGrade = :grade))
              and (:minPrice is null or a.currentPrice >= :minPrice)
              and (:maxPrice is null or a.currentPrice <= :maxPrice)
            """)
    Page<Auction> searchPublic(@Param("tab") String tab,
                               @Param("now") LocalDateTime now,
                               @Param("since") LocalDateTime since,
                               @Param("categoryId") long categoryId,
                               @Param("grade") ConditionGrade grade,
                               @Param("minPrice") BigDecimal minPrice,
                               @Param("maxPrice") BigDecimal maxPrice,
                               Pageable pageable);

    @EntityGraph(attributePaths = {"product", "product.category"})
    @Query(value = """
            select a from Auction a join a.product p
            where (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%')))
              and (:filterStatus = false or a.status = :status)
            """,
            countQuery = """
            select count(a) from Auction a join a.product p
            where (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%')))
              and (:filterStatus = false or a.status = :status)
            """)
    Page<Auction> searchAdmin(@Param("keyword") String keyword,
                              @Param("filterStatus") boolean filterStatus,
                              @Param("status") AuctionStatus status,
                              Pageable pageable);

    boolean existsByProductIdAndStatusIn(Long productId, Collection<AuctionStatus> statuses);

    @Query("""
            select a.id from Auction a
            where a.status = :status and a.startTime <= :now
            order by a.startTime, a.id
            """)
    List<Long> findIdsDueToStart(@Param("status") AuctionStatus status,
                                 @Param("now") LocalDateTime now,
                                 Pageable pageable);

    @Query("""
            select a.id from Auction a
            where a.status = :status and a.endTime <= :now
            order by a.endTime, a.id
            """)
    List<Long> findIdsDueToEnd(@Param("status") AuctionStatus status,
                               @Param("now") LocalDateTime now,
                               Pageable pageable);
}
