package com.openmesh.vpn.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_identities")
public class AgentIdentityEntity {

    @Id
    private UUID id;

    @Column(name = "server_id", nullable = false)
    private UUID nodeId;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(nullable = false)
    private String status;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AgentIdentityEntity() {
    }

    public AgentIdentityEntity(UUID id, UUID nodeId, String tokenHash, String status,
                               Instant lastSeenAt, Instant createdAt, Instant revokedAt) {
        this.id = id;
        this.nodeId = nodeId;
        this.tokenHash = tokenHash;
        this.status = status;
        this.lastSeenAt = lastSeenAt;
        this.createdAt = createdAt;
        this.revokedAt = revokedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getNodeId() {
        return nodeId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getStatus() {
        return status;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}