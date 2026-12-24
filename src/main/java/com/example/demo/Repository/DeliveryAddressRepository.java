package com.example.demo.Repository;

import com.example.demo.Entity.DeliveryAddress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeliveryAddressRepository extends JpaRepository<DeliveryAddress, Long> {
    List<DeliveryAddress> findByCustomerIdOrderByUpdatedAtDescIdDesc(Long customerId);
    Optional<DeliveryAddress> findByIdAndCustomerId(Long id, Long customerId);
    void deleteByIdAndCustomerId(Long id, Long customerId);
}
