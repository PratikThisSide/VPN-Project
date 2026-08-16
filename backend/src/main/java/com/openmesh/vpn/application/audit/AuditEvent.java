package com.openmesh.vpn.application.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEvent(
        UUID actorId,
        String actorRole,
        String action,
        String resourceType,
        UUID resourceId,
        String ipAddress,
        String userAgent,
        Outcome outcome,
        Map<String, Object> metadata,
        Instant occurredAt
) {

    public enum Outcome {
        SUCCESS,
        FAILURE
    }
}