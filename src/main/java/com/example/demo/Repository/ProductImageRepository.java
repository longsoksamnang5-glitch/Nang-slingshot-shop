package com.example.demo.Repository;

import com.example.demo.Entity.ProductImage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    @EntityGraph(attributePaths = "product")
    List<ProductImage> findByProductIdIn(Collection<Long> productIds);
}
