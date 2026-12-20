package com.example.demo.Repository;

import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.SaleMode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

public interface ProductListingDetailsRepository extends JpaRepository<ProductListingDetails, Long> {

    Optional<ProductListingDetails> findByProductId(Long productId);

    boolean existsByProductId(Long productId);

    List<ProductListingDetails> findByProductIdIn(Collection<Long> productIds);

    @Query(value = """
            select d from ProductListingDetails d join d.product p
            where d.listingType = :listingType
              and (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%'))
                                 or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and (:filterGrade = false or d.conditionGrade = :grade)
            """,
            countQuery = """
            select count(d) from ProductListingDetails d join d.product p
            where d.listingType = :listingType
              and (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%'))
                                 or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and (:filterGrade = false or d.conditionGrade = :grade)
            """)
    Page<ProductListingDetails> searchSecondHand(@Param("keyword") String keyword,
                                                  @Param("filterGrade") boolean filterGrade,
                                                  @Param("grade") ConditionGrade grade,
                                                  @Param("listingType") ListingType listingType,
                                                  Pageable pageable);

    @Query(value = """
            select d from ProductListingDetails d join d.product p
            where d.listingType = com.example.demo.enums.ListingType.SECOND_HAND
              and d.saleMode = com.example.demo.enums.SaleMode.FIXED_PRICE
              and p.status = com.example.demo.enums.ProductStatus.ACTIVE
              and p.stockQuantity > 0
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:grade is null or d.conditionGrade = :grade)
              and (:minPrice is null or p.sellingPrice >= :minPrice)
              and (:maxPrice is null or p.sellingPrice <= :maxPrice)
            """,
            countQuery = """
            select count(d) from ProductListingDetails d join d.product p
            where d.listingType = com.example.demo.enums.ListingType.SECOND_HAND
              and d.saleMode = com.example.demo.enums.SaleMode.FIXED_PRICE
              and p.status = com.example.demo.enums.ProductStatus.ACTIVE
              and p.stockQuantity > 0
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:grade is null or d.conditionGrade = :grade)
              and (:minPrice is null or p.sellingPrice >= :minPrice)
              and (:maxPrice is null or p.sellingPrice <= :maxPrice)
            """)
    Page<ProductListingDetails> searchPublicSecondHand(@Param("categoryId") long categoryId,
                                                        @Param("grade") ConditionGrade grade,
                                                        @Param("minPrice") BigDecimal minPrice,
                                                        @Param("maxPrice") BigDecimal maxPrice,
                                                        Pageable pageable);

    @EntityGraph(attributePaths = {"product", "product.category", "product.images"})
    @Query("""
            select d from ProductListingDetails d
            where d.product.id = :productId
              and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND
              and d.saleMode = com.example.demo.enums.SaleMode.FIXED_PRICE
              and d.product.status = com.example.demo.enums.ProductStatus.ACTIVE
              and d.product.stockQuantity > 0
            """)
    Optional<ProductListingDetails> findPublicSecondHand(@Param("productId") Long productId);
}
