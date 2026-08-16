package com.openmesh.vpn.application.agents;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AgentIdentityRepositoryPort;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.application.auth.TokenFactory;
import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.agent.AgentStatus;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;
import com.openmesh.vpn.testutil.FixedTimeSource;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentHeartbeatServiceTest {

    private static final Instant NOW = Instant.parse("2026-02-01T00:00:00Z");
    private static final NodeId NODE = NodeId.random();
    private static final NodeId OTHER_NODE = NodeId.random();

    @Mock
    private AgentIdentityRepositoryPort agentIdentities;

    @Mock
    private NodeRepositoryPort nodes;

    @Mock
    private AuditPort audit;

    private AgentHeartbeatService service;
    private SimpleMeterRegistry meters;
    private ListAppender<ILoggingEvent> logCapture;

    @BeforeEach
    void setUp() {
        meters = new SimpleMeterRegistry();
        service = new AgentHeartbeatService(agentIdentities, nodes, audit,
                new FixedTimeSource(NOW), meters);

        Logger logger = (Logger) LoggerFactory.getLogger(AgentHeartbeatService.class);
        logCapture = new ListAppender<>();
        logCapture.start();
        logger.addAppender(logCapture);
    }

    @AfterEach
    void tearDown() {
        Logger logger = (Logger) LoggerFactory.getLogger(AgentHeartbeatService.class);
        logger.detachAppender(logCapture);
    }

    private static AgentIdentity activeIdentity(NodeId nodeId) {
        return new AgentIdentity(AgentId.random(), nodeId, TokenFactory.sha256Hex("raw-secret"),
                AgentStatus.ACTIVE, null, NOW, null);
    }

    private static VpnNode node(NodeStatus status) {
        return new VpnNode(NODE, "node-1", "NL", "ams", null, "manual", "203.0.113.10",
                "203.0.113.10:51820", "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=",
                "wg0", "10.100.0.0/16", List.of("10.100.0.1"), status, 250,
                status == NodeStatus.PROVISIONING ? null : NOW, NOW, NOW);
    }

    @Test
    void unknownCredentialIsRejectedAndAudited() {
        when(agentIdentities.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.heartbeat("garbage", NODE))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.UNAUTHORIZED));

        verify(audit).record(argThat(event -> event.action().equals("AGENT_AUTH_FAILURE")
                && event.outcome() == AuditEvent.Outcome.FAILURE));
        assertThat(meters.counter("agent.auth.failure", "reason", "invalid_credential").count())
                .isEqualTo(1);
    }

    @Test
    void revokedCredentialIsRejected() {
        AgentIdentity revoked = new AgentIdentity(AgentId.random(), NODE,
                TokenFactory.sha256Hex("raw-secret"), AgentStatus.REVOKED, NOW, NOW, NOW);
        when(agentIdentities.findByTokenHash(any())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.heartbeat("raw-secret", NODE))
                .isInstanceOf(DomainException.class);

        assertThat(meters.counter("agent.auth.failure", "reason", "revoked").count()).isEqualTo(1);
        verify(nodes, never()).save(any());
    }

    @Test
    void credentialBoundToAnotherNodeIsRejected() {
        when(agentIdentities.findByTokenHash(any())).thenReturn(
                Optional.of(activeIdentity(OTHER_NODE)));

        assertThatThrownBy(() -> service.heartbeat("raw-secret", NODE))
                .isInstanceOf(DomainException.class);

        assertThat(meters.counter("agent.auth.failure", "reason", "node_mismatch").count())
                .isEqualTo(1);
    }

    @Test
    void validHeartbeatPromotesProvisioningNodeToActiveAndRecordsSeen() {
        AgentIdentity identity = activeIdentity(NODE);
        when(agentIdentities.findByTokenHash(any())).thenReturn(Optional.of(identity));
        when(agentIdentities.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(nodes.findById(NODE)).thenReturn(Optional.of(node(NodeStatus.PROVISIONING)));
        when(nodes.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.heartbeat("raw-secret", NODE);

        verify(agentIdentities).save(argThat(i -> i.lastSeenAt() != null));
        verify(nodes).save(argThat(n -> n.status() == NodeStatus.ACTIVE
                && n.lastHeartbeatAt() != null));
        verify(audit).record(argThat(event -> event.action().equals("AGENT_HEARTBEAT")));
        assertThat(meters.counter("agent.heartbeat", "outcome", "success").count()).isEqualTo(1);
    }

    @Test
    void validHeartbeatOnActiveNodeDoesNotReAudit() {
        AgentIdentity identity = activeIdentity(NODE);
        when(agentIdentities.findByTokenHash(any())).thenReturn(Optional.of(identity));
        when(agentIdentities.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(nodes.findById(NODE)).thenReturn(Optional.of(node(NodeStatus.ACTIVE)));
        when(nodes.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.heartbeat("raw-secret", NODE);

        verify(audit, never()).record(argThat(event -> event.action().equals("AGENT_HEARTBEAT")));
        assertThat(meters.counter("agent.heartbeat", "outcome", "success").count()).isEqualTo(1);
    }

    @Test
    void rawCredentialsNeverAppearInLogsOrAuditMetadata() {
        AgentIdentity identity = activeIdentity(NODE);
        when(agentIdentities.findByTokenHash(any())).thenReturn(Optional.empty());
        when(agentIdentities.findByTokenHash(TokenFactory.sha256Hex("raw-secret")))
                .thenReturn(Optional.of(identity));
        when(agentIdentities.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(nodes.findById(NODE)).thenReturn(Optional.of(node(NodeStatus.PROVISIONING)));
        when(nodes.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.heartbeat("raw-secret", NODE);
        assertThatThrownBy(() -> service.heartbeat("garbage-credential", NODE))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.UNAUTHORIZED));

        for (ILoggingEvent event : logCapture.list) {
            assertThat(event.getFormattedMessage()).doesNotContain("raw-secret", "garbage-credential");
        }
    }
}