package com.example.demo.service;

import com.example.demo.Entity.AuditLog;
import com.example.demo.Repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void log(String username, String action, String entityName, Long entityId, String details) {
        String safe = details;
        if (safe != null && safe.length() > 1000) {
            safe = safe.substring(0, 1000);
        }
        auditLogRepository.save(new AuditLog(username, action, entityName, entityId, safe));
    }
}