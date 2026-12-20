package com.example.demo.service;

import com.example.demo.Entity.Supplier;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.StockTransactionRepository;
import com.example.demo.Repository.SupplierRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final AuditService auditService;

    public SupplierService(SupplierRepository supplierRepository,
                           StockTransactionRepository stockTransactionRepository,
                           AuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.stockTransactionRepository = stockTransactionRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Supplier> findAll() {
        return supplierRepository.findAll(Sort.by("name"));
    }

    @Transactional
    public Supplier create(Supplier form, String username) {
        Supplier supplier = new Supplier();
        supplier.setName(form.getName().trim());
        supplier.setPhone(form.getPhone());
        supplier.setEmail(form.getEmail());
        supplier.setAddress(form.getAddress());
        supplierRepository.save(supplier);
        auditService.log(username, "SUPPLIER_CREATED", "Supplier", supplier.getId(), supplier.getName());
        return supplier;
    }

    @Transactional
    public void delete(Long id, String username) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Supplier not found"));
        if (stockTransactionRepository.existsBySupplierId(id)) {
            throw new BusinessException("\"" + supplier.getName()
                    + "\" is used in the stock history and cannot be deleted.");
        }
        supplierRepository.delete(supplier);
        auditService.log(username, "SUPPLIER_DELETED", "Supplier", id, supplier.getName());
    }
}