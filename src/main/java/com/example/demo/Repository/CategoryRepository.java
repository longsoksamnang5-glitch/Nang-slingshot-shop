package com.example.demo.Repository;

import com.example.demo.Entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsByName(String name);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    @Query(value = """
            select c from Category c
            where (:keyword = ''
                   or lower(c.name) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(c.description, '')) like lower(concat('%', :keyword, '%')))
              and (:productFilter = 'ALL'
                   or (:productFilter = 'HAS_PRODUCTS'
                       and exists (select p.id from Product p where p.category.id = c.id))
                   or (:productFilter = 'EMPTY'
                       and not exists (select p.id from Product p where p.category.id = c.id)))
            """,
            countQuery = """
            select count(c) from Category c
            where (:keyword = ''
                   or lower(c.name) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(c.description, '')) like lower(concat('%', :keyword, '%')))
              and (:productFilter = 'ALL'
                   or (:productFilter = 'HAS_PRODUCTS'
                       and exists (select p.id from Product p where p.category.id = c.id))
                   or (:productFilter = 'EMPTY'
                       and not exists (select p.id from Product p where p.category.id = c.id)))
            """)
    Page<Category> search(@Param("keyword") String keyword,
                          @Param("productFilter") String productFilter,
                          Pageable pageable);
}