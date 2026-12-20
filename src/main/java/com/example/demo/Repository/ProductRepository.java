package com.example.demo.Repository;

import com.example.demo.Entity.Product;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.SaleMode;
import com.example.demo.enums.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Collection;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    long countByCategoryId(Long categoryId);

    @Query("""
            select p.category.id, count(p) from Product p
            where not exists (
                select d.id from ProductListingDetails d
                where d.product.id = p.id
                  and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            group by p.category.id
            """)
    List<Object[]> countProductsPerCategory();

    List<Product> findByStatusOrderByNameAsc(ProductStatus status);

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where p.status = com.example.demo.enums.ProductStatus.INACTIVE
              and p.stockQuantity > 0
              and exists (select d.id from ProductListingDetails d
                          where d.product.id = p.id and d.saleMode = :saleMode)
              and not exists (select a.id from Auction a
                              where a.product.id = p.id and a.status in :runningStatuses)
            order by p.name, p.id
            """)
    List<Product> findAuctionableProducts(@Param("saleMode") SaleMode saleMode,
                                          @Param("runningStatuses") Collection<AuctionStatus> runningStatuses);

    @EntityGraph(attributePaths = "category")
    List<Product> findTop8ByStatusOrderByCreatedAtDesc(ProductStatus status);

    @EntityGraph(attributePaths = "category")
    List<Product> findTop4ByStatusAndCategoryIdAndIdNotOrderByNameAsc(
            ProductStatus status, Long categoryId, Long id);

    @EntityGraph(attributePaths = {"category", "images"})
    @Query("""
            select p from Product p
            where p.id = :id and p.status = :status
              and not exists (
                select d.id from ProductListingDetails d
                where d.product.id = p.id
                  and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            """)
    Optional<Product> findByIdAndStatus(@Param("id") Long id,
                                        @Param("status") ProductStatus status);

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where p.status = :status
              and not exists (
                select d.id from ProductListingDetails d
                where d.product.id = p.id
                  and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            """)
    List<Product> findFeaturedProducts(@Param("status") ProductStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Product p
            where p.status = :status and p.category.id = :categoryId and p.id <> :excludedId
              and not exists (
                select d.id from ProductListingDetails d
                where d.product.id = p.id
                  and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            """)
    List<Product> findRelatedProducts(@Param("status") ProductStatus status,
                                      @Param("categoryId") Long categoryId,
                                      @Param("excludedId") Long excludedId,
                                      Pageable pageable);

    @Query(value = """
            select p from Product p join fetch p.category c
            where p.status = :status
              and (:categoryId = 0 or c.id = :categoryId)
              and (:keyword = ''
                   or lower(p.name) like lower(concat('%', :keyword, '%'))
                   or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and not exists (
                    select d.id from ProductListingDetails d
                    where d.product.id = p.id
                      and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            """,
            countQuery = """
            select count(p) from Product p join p.category c
            where p.status = :status
              and (:categoryId = 0 or c.id = :categoryId)
              and (:keyword = ''
                   or lower(p.name) like lower(concat('%', :keyword, '%'))
                   or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and not exists (
                    select d.id from ProductListingDetails d
                    where d.product.id = p.id
                      and d.listingType = com.example.demo.enums.ListingType.SECOND_HAND)
            """)
    Page<Product> searchActiveProducts(@Param("keyword") String keyword,
                                       @Param("categoryId") long categoryId,
                                       @Param("status") ProductStatus status,
                                       Pageable pageable);

    /** Loads the product and locks its row until the transaction ends. Used for every stock change. */
    @Query(value = "select p.* from products p where p.id = :id for update", nativeQuery = true)
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    @Query("select p from Product p where p.stockQuantity > 0 and p.stockQuantity <= p.minStockAlert order by p.stockQuantity asc")
    List<Product> findLowStockProducts();

    @Query("select p from Product p where p.stockQuantity <= 0 order by p.name asc")
    List<Product> findOutOfStockProducts();

    @Query("select count(p) from Product p where p.stockQuantity > 0 and p.stockQuantity <= p.minStockAlert")
    long countLowStock();

    @Query("select count(p) from Product p where p.stockQuantity <= 0")
    long countOutOfStock();

    @Query("select sum(p.stockQuantity) from Product p")
    Long sumStockUnits();

    @Query("select sum(p.stockQuantity * p.costPrice) from Product p")
    BigDecimal sumInventoryCostValue();

    /**
     * Admin product search. No parameter is ever null:
     * keyword "" = no keyword filter, categoryId 0 = all categories,
     * filterStatus false = all statuses, stock "" = all stock levels (OUT, LOW or IN).
     */
    @Query(value = """
            select p from Product p join fetch p.category
            where (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%'))
                                 or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:filterStatus = false or p.status = :status)
              and (:stock = ''
                   or (:stock = 'OUT' and p.stockQuantity <= 0)
                   or (:stock = 'LOW' and p.stockQuantity > 0 and p.stockQuantity <= p.minStockAlert)
                   or (:stock = 'IN' and p.stockQuantity > p.minStockAlert))
            """,
            countQuery = """
            select count(p) from Product p
            where (:keyword = '' or lower(p.name) like lower(concat('%', :keyword, '%'))
                                 or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and (:categoryId = 0 or p.category.id = :categoryId)
              and (:filterStatus = false or p.status = :status)
              and (:stock = ''
                   or (:stock = 'OUT' and p.stockQuantity <= 0)
                   or (:stock = 'LOW' and p.stockQuantity > 0 and p.stockQuantity <= p.minStockAlert)
                   or (:stock = 'IN' and p.stockQuantity > p.minStockAlert))
            """)
    Page<Product> search(@Param("keyword") String keyword,
                         @Param("categoryId") long categoryId,
                         @Param("filterStatus") boolean filterStatus,
                         @Param("status") ProductStatus status,
                         @Param("stock") String stock,
                         Pageable pageable);
}