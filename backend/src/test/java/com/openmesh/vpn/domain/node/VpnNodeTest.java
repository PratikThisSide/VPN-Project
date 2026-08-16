package com.openmesh.vpn.domain.node;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VpnNodeTest {

    private static final Instant NOW = TimeSource.system().now();

    private static VpnNode node(NodeStatus status, Instant lastHeartbeatAt) {
        return new VpnNode(NodeId.random(), "ams-1", "NL", "ams", null, "manual",
                "203.0.113.10", "203.0.113.10:51820",
                "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=", "wg0", "10.100.0.0/16",
                List.of("10.100.0.1"), status, 250, lastHeartbeatAt, NOW, NOW);
    }

    @Test
    void heartbeatPromotesProvisioningNodeToActive() {
        VpnNode node = node(NodeStatus.PROVISIONING, null);
        VpnNode beat = node.markHeartbeat(NOW);

        assertThat(beat.status()).isEqualTo(NodeStatus.ACTIVE);
        assertThat(beat.lastHeartbeatAt()).isEqualTo(NOW);
    }

    @Test
    void heartbeatRevivesOfflineNodeToActive() {
        VpnNode node = node(NodeStatus.OFFLINE, NOW);
        VpnNode beat = node.markHeartbeat(NOW);

        assertThat(beat.status()).isEqualTo(NodeStatus.ACTIVE);
    }

    @Test
    void heartbeatDoesNotLeaveDrainingOrDecommissionedStates() {
        assertThat(node(NodeStatus.DRAINING, NOW).markHeartbeat(NOW).status())
                .isEqualTo(NodeStatus.DRAINING);
        assertThat(node(NodeStatus.DECOMMISSIONED, NOW).markHeartbeat(NOW).status())
                .isEqualTo(NodeStatus.DECOMMISSIONED);
    }

    @Test
    void transitionRejectsDecommissionedToActive() {
        VpnNode node = node(NodeStatus.DECOMMISSIONED, NOW);

        assertThatThrownBy(() -> node.transitionTo(NodeStatus.ACTIVE, NOW))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_CONFLICT));
    }

    @Test
    void transitionAllowsProvisioningToActive() {
        assertThat(node(NodeStatus.PROVISIONING, null).transitionTo(NodeStatus.ACTIVE, NOW).status())
                .isEqualTo(NodeStatus.ACTIVE);
    }

    @Test
    void updateKeepsProtectedFields() {
        VpnNode updated = node(NodeStatus.ACTIVE, NOW)
                .withUpdated("renamed", null, null, null, null, null, null, NOW);

        assertThat(updated.name()).isEqualTo("renamed");
        assertThat(updated.status()).isEqualTo(NodeStatus.ACTIVE);
        assertThat(updated.publicKey()).isEqualTo(node(NodeStatus.ACTIVE, NOW).publicKey());
    }

    @Test
    void invalidPublicKeyIsRejected() {
        assertThatThrownBy(() -> new VpnNode(NodeId.random(), "x", "NL", "r", null, "manual",
                "1.2.3.4", "1.2.3.4:51820", "short-key", "wg0", "10.0.0.0/16",
                List.of(), NodeStatus.PROVISIONING, 250, null, NOW, NOW))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.VALIDATION_FAILED));
    }
}