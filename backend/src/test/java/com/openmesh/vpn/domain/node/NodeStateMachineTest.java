package com.openmesh.vpn.domain.node;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NodeStateMachineTest {

    @Test
    void provisioningCanReachActiveOfflineAndDecommissioned() {
        assertThat(NodeStateMachine.canTransition(NodeStatus.PROVISIONING, NodeStatus.ACTIVE)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.PROVISIONING, NodeStatus.OFFLINE)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.PROVISIONING, NodeStatus.DECOMMISSIONED)).isTrue();
    }

    @Test
    void activeCanDrainGoOfflineOrDecommission() {
        assertThat(NodeStateMachine.canTransition(NodeStatus.ACTIVE, NodeStatus.DRAINING)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.ACTIVE, NodeStatus.OFFLINE)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.ACTIVE, NodeStatus.DECOMMISSIONED)).isTrue();
    }

    @Test
    void drainingCanOnlyGoOfflineOrDecommission() {
        assertThat(NodeStateMachine.canTransition(NodeStatus.DRAINING, NodeStatus.OFFLINE)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.DRAINING, NodeStatus.DECOMMISSIONED)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.DRAINING, NodeStatus.ACTIVE)).isFalse();
    }

    @Test
    void offlineCanReactivateOrDecommission() {
        assertThat(NodeStateMachine.canTransition(NodeStatus.OFFLINE, NodeStatus.ACTIVE)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.OFFLINE, NodeStatus.DECOMMISSIONED)).isTrue();
        assertThat(NodeStateMachine.canTransition(NodeStatus.OFFLINE, NodeStatus.DRAINING)).isFalse();
    }

    @Test
    void decommissionedIsTerminal() {
        assertThat(NodeStateMachine.canTransition(NodeStatus.DECOMMISSIONED, NodeStatus.ACTIVE)).isFalse();
        assertThat(NodeStateMachine.canTransition(NodeStatus.DECOMMISSIONED, NodeStatus.PROVISIONING)).isFalse();
        assertThat(NodeStateMachine.canTransition(NodeStatus.DECOMMISSIONED, NodeStatus.OFFLINE)).isFalse();
        assertThat(NodeStateMachine.canTransition(NodeStatus.DECOMMISSIONED, NodeStatus.DECOMMISSIONED)).isFalse();
    }

    @Test
    void requireTransitionRejectsInvalidAndReportsConflict() {
        assertThatThrownBy(() ->
                NodeStateMachine.requireTransition(NodeStatus.DECOMMISSIONED, NodeStatus.ACTIVE))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_CONFLICT));
    }
}