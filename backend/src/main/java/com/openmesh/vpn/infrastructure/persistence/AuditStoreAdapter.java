package com.openmesh.vpn.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AuditStoreAdapter implements AuditPort {

    private final AuditEventJpaRepository repository;
    private final ObjectMapper objectMapper;

    public AuditStoreAdapter(AuditEventJpaRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEvent event) {
        AuditLogEntity entity = new AuditLogEntity();
        entity.setActorId(event.actorId());
        entity.setActorRole(event.actorRole());
        entity.setAction(event.action());
        entity.setResourceType(event.resourceType());
        entity.setResourceId(event.resourceId());
        entity.setIpAddress(event.ipAddress());
        entity.setUserAgent(truncate(event.userAgent(), 255));
        entity.setOutcome(event.outcome().name());
        entity.setMetadata(serialize(event.metadata()));
        entity.setOccurredAt(event.occurredAt());
        repository.save(entity);
    }

    private String serialize(java.util.Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("failed to serialize audit metadata", e);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}