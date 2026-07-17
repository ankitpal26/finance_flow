package com.financeflow.tracker.audit.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SecurityAuditEventRepository extends JpaRepository<SecurityAuditEvent, UUID> {
    Page<SecurityAuditEvent> findAllByActorUserIdOrderByCreatedAtDesc(UUID actorUserId, Pageable pageable);
}
