package com.openmesh.vpn.api.agent;

import com.openmesh.vpn.api.common.AgentPrincipal;
import com.openmesh.vpn.application.agents.AgentHeartbeatService;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.node.NodeId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/agent")
public class AgentController {

    private final AgentHeartbeatService heartbeatService;

    public AgentController(AgentHeartbeatService heartbeatService) {
        this.heartbeatService = heartbeatService;
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat(Authentication authentication,
                                          @Valid @RequestBody HeartbeatRequest request,
                                          HttpServletRequest http) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AgentPrincipal)) {
            throw new DomainException(DomainErrorCode.UNAUTHORIZED,
                    "Valid agent credential required");
        }
        NodeId nodeId = NodeId.from(request.nodeId());
        String credential = bearerToken(http);
        if (credential == null) {
            throw new DomainException(DomainErrorCode.UNAUTHORIZED,
                    "Valid agent credential required");
        }
        heartbeatService.heartbeat(credential, nodeId);
        return ResponseEntity.noContent().build();
    }

    private static String bearerToken(HttpServletRequest http) {
        String header = http.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return null;
    }

    public record HeartbeatRequest(@NotNull UUID nodeId) {
    }
}