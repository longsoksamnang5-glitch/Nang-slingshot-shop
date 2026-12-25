package com.example.demo.Repository;

import com.example.demo.Entity.Product;
import com.example.demo.enums.ProductStatus;
import com.example.demo.dto.RankedShopProductRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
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

    @Query(value = """
            select p.id as id, p.name as name, p.sku as sku,
                   c.id as categoryId, c.name as categoryName, p.description as description,
                   p.selling_price as price, p.stock_quantity as stock,
                   p.min_stock_alert as minStockAlert,
                   (select pi.image_url from product_images pi
                    where pi.product_id = p.id
                    order by pi.main_image desc, pi.id asc limit 1) as imageUrl,
                   coalesce(s.popular_units, 0) as popularUnits,
                   coalesce(s.all_time_units, 0) as allTimeUnits,
                   p.pinned as pinned
            from products p
            join categories c on c.id = p.category_id
            left join (
                select oi.product_id,
                       sum(oi.quantity) as all_time_units,
                       sum(case when o.created_at >= :since then oi.quantity else 0 end) as popular_units
                from order_items oi
                join orders o on o.id = oi.order_id
                where o.status <> 'CANCELLED'
                  and not exists (
                      select 1 from payments refunded
                      where refunded.order_id = o.id and refunded.status = 'REFUNDED')
                  and (o.status = 'DELIVERED' or exists (
                      select 1 from payments paid
                      where paid.order_id = o.id and paid.status = 'PAID'))
                group by oi.product_id
            ) s on s.product_id = p.id
            where p.status = 'ACTIVE'
              and (:categoryId = 0 or p.category_id = :categoryId)
              and (:keyword = ''
                   or lower(p.name) like lower(concat('%', :keyword, '%'))
                   or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and not exists (
                  select d.id from product_listing_details d
                  where d.product_id = p.id and d.listing_type = 'SECOND_HAND')
            order by case when p.stock_quantity > 0 then 0 else 1 end asc,
                     case when :sort = 'popular' and p.pinned = 1 then 0 else 1 end asc,
                     case when :sort = 'popular' then coalesce(s.popular_units, 0) else 0 end desc,
                     case when :sort = 'popular' then coalesce(s.all_time_units, 0) else 0 end desc,
                     case when :sort in ('popular', 'newest') then p.created_at else null end desc,
                     case when :sort = 'name' then p.name else null end asc,
                     case when :sort = 'price-low' then p.selling_price else null end asc,
                     case when :sort = 'price-high' then p.selling_price else null end desc,
                     case when :sort in ('name', 'price-low') then p.id else null end asc,
                     case when :sort in ('popular', 'newest', 'price-high') then p.id else null end desc
            """,
            countQuery = """
            select count(*)
            from products p
            where p.status = 'ACTIVE'
              and (:categoryId = 0 or p.category_id = :categoryId)
              and (:keyword = ''
                   or lower(p.name) like lower(concat('%', :keyword, '%'))
                   or lower(p.sku) like lower(concat('%', :keyword, '%')))
              and not exists (
                  select d.id from product_listing_details d
                  where d.product_id = p.id and d.listing_type = 'SECOND_HAND')
            """,
            nativeQuery = true)
    Page<RankedShopProductRow> searchRankedActiveProducts(@Param("keyword") String keyword,
                                                          @Param("categoryId") long categoryId,
                                                          @Param("since") java.time.LocalDateTime since,
                                                          @Param("sort") String sort,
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