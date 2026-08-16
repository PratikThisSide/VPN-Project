package com.openmesh.vpn.domain.agent;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.node.NodeId;

import java.time.Instant;

/**
 * Agent identity bound to a VPN node. Only the SHA-256 hash of the credential
 * is ever stored; the raw credential is returned exactly once at issuance.
 */
public record AgentIdentity(
        AgentId id,
        NodeId nodeId,
        String tokenHash,
        AgentStatus status,
        Instant lastSeenAt,
        Instant createdAt,
        Instant revokedAt
) {

    public AgentIdentity {
        if (nodeId == null) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Node must not be null");
        }
        if (tokenHash == null || tokenHash.length() != 64 || !tokenHash.matches("^[0-9a-f]{64}$")) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Token hash must be a 64-character hex SHA-256 digest");
        }
        if (status == null) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Status must not be null");
        }
    }

    public boolean isActive() {
        return status == AgentStatus.ACTIVE;
    }

    public AgentIdentity revoke(Instant at) {
        if (status == AgentStatus.REVOKED) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT, "Agent identity already revoked");
        }
        return new AgentIdentity(id, nodeId, tokenHash, AgentStatus.REVOKED, lastSeenAt, createdAt, at);
    }

    public AgentIdentity markSeen(Instant at) {
        return new AgentIdentity(id, nodeId, tokenHash, status, at, createdAt, revokedAt);
    }
}