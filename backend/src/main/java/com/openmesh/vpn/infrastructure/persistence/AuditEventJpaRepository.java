package com.openmesh.vpn.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventJpaRepository extends JpaRepository<AuditLogEntity, Long> {
}