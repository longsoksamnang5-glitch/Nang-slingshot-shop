package com.example.demo.Repository;

import com.example.demo.Entity.Cart;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {

    @EntityGraph(attributePaths = {"items", "items.product"})
    Optional<Cart> findByCustomerId(Long customerId);

    void deleteByCustomerId(Long customerId);
}
