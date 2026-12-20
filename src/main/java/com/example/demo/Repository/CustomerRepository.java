package com.example.demo.Repository;

import com.example.demo.Entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByEmail(String email);
    Optional<Customer> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);

    /** keyword "" = everybody. */
    @Query(value = """
            select c from Customer c
            where (:keyword = '' or lower(c.fullName) like lower(concat('%', :keyword, '%'))
                                 or lower(coalesce(c.email, '')) like lower(concat('%', :keyword, '%'))
                                 or c.phone like concat('%', :keyword, '%'))
            """,
            countQuery = """
            select count(c) from Customer c
            where (:keyword = '' or lower(c.fullName) like lower(concat('%', :keyword, '%'))
                                 or lower(coalesce(c.email, '')) like lower(concat('%', :keyword, '%'))
                                 or c.phone like concat('%', :keyword, '%'))
            """)
    Page<Customer> search(@Param("keyword") String keyword, Pageable pageable);
}