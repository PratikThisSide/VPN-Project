package com.openmesh.vpn.api.nodes;

import com.openmesh.vpn.api.common.AuthenticatedPrincipal;
import com.openmesh.vpn.application.agents.AgentService;
import com.openmesh.vpn.domain.agent.AgentId;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/nodes/{nodeId}/agents")
@PreAuthorize("hasRole('ADMIN')")
public class NodeAgentsController {

    private final AgentService agentService;

    public NodeAgentsController(AgentService agentService) {
        this.agentService = agentService;
    }

    /**
     * Issues a new agent credential for the node. The credential is returned
     * exactly once; only its hash is stored.
     */
    @PostMapping
    public ResponseEntity<AgentCredentialResponse> register(@PathVariable UUID nodeId) {
        AgentService.AgentCredentials credentials =
                agentService.register(NodeId.from(nodeId));
        return ResponseEntity.status(HttpStatus.CREATED).body(new AgentCredentialResponse(
                credentials.agentId().value(), credentials.credential()));
    }

    @GetMapping
    public ResponseEntity<List<AgentIdentityResponse>> list(@PathVariable UUID nodeId) {
        List<AgentIdentityResponse> identities =
                agentService.listByNode(NodeId.from(nodeId)).stream()
                        .map(AgentIdentityResponse::of).toList();
        return ResponseEntity.ok(identities);
    }

    @PostMapping("/{agentId}/revoke")
    public ResponseEntity<Void> revoke(Authentication authentication,
                                       @PathVariable UUID nodeId,
                                       @PathVariable UUID agentId) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        agentService.revoke(new UserId(principal.userId()), AgentId.from(agentId));
        return ResponseEntity.noContent().build();
    }

    public record AgentCredentialResponse(UUID agentId, String credential) {
    }

    public record AgentIdentityResponse(UUID id, String status, Instant lastSeenAt,
                                        Instant createdAt, Instant revokedAt) {

        static AgentIdentityResponse of(AgentIdentity identity) {
            return new AgentIdentityResponse(identity.id().value(), identity.status().name(),
                    identity.lastSeenAt(), identity.createdAt(), identity.revokedAt());
        }
    }
}