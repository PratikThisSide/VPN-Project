package com.openmesh.vpn.domain.agent;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.node.NodeId;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentIdentityTest {

    private static final String HASH = "ab".repeat(32);

    @Test
    void createdAgentIsActive() {
        AgentIdentity identity = new AgentIdentity(AgentId.random(), NodeId.random(),
                HASH, AgentStatus.ACTIVE, null, Instant.now(), null);

        assertThat(identity.isActive()).isTrue();
        assertThat(identity.lastSeenAt()).isNull();
    }

    @Test
    void markSeenRecordsTimestamp() {
        AgentIdentity identity = new AgentIdentity(AgentId.random(), NodeId.random(),
                HASH, AgentStatus.ACTIVE, null, Instant.parse("2026-01-01T00:00:00Z"), null);

        AgentIdentity seen = identity.markSeen(Instant.parse("2026-01-02T00:00:00Z"));

        assertThat(seen.lastSeenAt()).isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
        assertThat(seen.status()).isEqualTo(AgentStatus.ACTIVE);
    }

    @Test
    void revokeMovesToRevokedAndRejectSecondRevoke() {
        AgentIdentity identity = new AgentIdentity(AgentId.random(), NodeId.random(),
                HASH, AgentStatus.ACTIVE, null, Instant.now(), null);

        AgentIdentity revoked = identity.revoke(Instant.now());

        assertThat(revoked.status()).isEqualTo(AgentStatus.REVOKED);
        assertThat(revoked.revokedAt()).isNotNull();

        assertThatThrownBy(() -> revoked.revoke(Instant.now()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_CONFLICT));
    }

    @Test
    void malformedTokenHashIsRejected() {
        assertThatThrownBy(() -> new AgentIdentity(AgentId.random(), NodeId.random(),
                "not-hex", AgentStatus.ACTIVE, null, Instant.now(), null))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.VALIDATION_FAILED));
    }
}