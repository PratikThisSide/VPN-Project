package com.openmesh.vpn.api.nodes;

import com.openmesh.vpn.api.common.AuthenticatedPrincipal;
import com.openmesh.vpn.application.nodes.NodeRequests;
import com.openmesh.vpn.application.nodes.NodeService;
import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;
import com.openmesh.vpn.domain.user.UserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/nodes")
@PreAuthorize("hasRole('ADMIN')")
public class NodesController {

    private final NodeService nodeService;

    public NodesController(NodeService nodeService) {
        this.nodeService = nodeService;
    }

    @PostMapping
    public ResponseEntity<NodeResponse> create(Authentication authentication,
                                               @Valid @RequestBody CreateNodeRequest request) {
        VpnNode node = nodeService.create(adminId(authentication), new NodeRequests.NewNode(
                request.name(), request.countryCode(), request.region(), request.city(),
                request.provider(), request.publicIp(), request.endpoint(), request.publicKey(),
                request.interfaceName(), request.subnetCidr(), request.dnsServers(),
                request.capacityMaxPeers() == null ? 0 : request.capacityMaxPeers()));
        return ResponseEntity.status(HttpStatus.CREATED).body(NodeResponse.of(node));
    }

    @GetMapping
    public ResponseEntity<List<NodeResponse>> list() {
        return ResponseEntity.ok(nodeService.list().stream().map(NodeResponse::of).toList());
    }

    @GetMapping("/{nodeId}")
    public ResponseEntity<NodeResponse> get(@PathVariable UUID nodeId) {
        return ResponseEntity.ok(NodeResponse.of(nodeService.get(NodeId.from(nodeId))));
    }

    @PatchMapping("/{nodeId}")
    public ResponseEntity<NodeResponse> update(Authentication authentication,
                                               @PathVariable UUID nodeId,
                                               @Valid @RequestBody UpdateNodeRequest request) {
        VpnNode node = nodeService.update(adminId(authentication), NodeId.from(nodeId),
                new NodeRequests.UpdateNode(request.name(), request.countryCode(), request.region(),
                        request.city(), request.publicIp(), request.endpoint(),
                        request.capacityMaxPeers()));
        return ResponseEntity.ok(NodeResponse.of(node));
    }

    @PostMapping("/{nodeId}/actions/{action}")
    public ResponseEntity<NodeResponse> action(Authentication authentication,
                                               @PathVariable UUID nodeId,
                                               @PathVariable String action) {
        NodeStatus target = NodeRequests.NodeAction.parse(action).target();
        VpnNode node = nodeService.transition(adminId(authentication), NodeId.from(nodeId), target);
        return ResponseEntity.ok(NodeResponse.of(node));
    }

    private static UserId adminId(Authentication authentication) {
        return new UserId(((AuthenticatedPrincipal) authentication.getPrincipal()).userId());
    }

    public record CreateNodeRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter ISO country code")
            String countryCode,
            @NotBlank @Size(max = 100) String region,
            @Size(max = 100) String city,
            @NotBlank @Size(max = 50) String provider,
            @NotBlank @Size(max = 64) String publicIp,
            @NotBlank @Size(max = 255) String endpoint,
            @NotBlank @Size(max = 44) String publicKey,
            @Size(max = 15) String interfaceName,
            @NotBlank @Size(max = 64) String subnetCidr,
            List<String> dnsServers,
            @Min(1) @Max(65535) Integer capacityMaxPeers) {
    }

    public record UpdateNodeRequest(
            @Size(max = 100) String name,
            @Pattern(regexp = "^[A-Z]{2}$", message = "must be a two-letter ISO country code")
            String countryCode,
            @Size(max = 100) String region,
            @Size(max = 100) String city,
            @Size(max = 64) String publicIp,
            @Size(max = 255) String endpoint,
            @Min(1) @Max(65535) Integer capacityMaxPeers) {
    }

    public record NodeResponse(UUID id, String name, String countryCode, String region,
                               String city, String provider, String publicIp, String endpoint,
                               String publicKey, String interfaceName, String subnetCidr,
                               List<String> dnsServers, String status, int capacityMaxPeers,
                               Instant lastHeartbeatAt, Instant createdAt, Instant updatedAt) {

        static NodeResponse of(VpnNode node) {
            return new NodeResponse(node.id().value(), node.name(), node.countryCode(),
                    node.region(), node.city(), node.provider(), node.publicIp(), node.endpoint(),
                    node.publicKey(), node.interfaceName(), node.subnetCidr(), node.dnsServers(),
                    node.status().name(), node.capacityMaxPeers(), node.lastHeartbeatAt(),
                    node.createdAt(), node.updatedAt());
        }
    }
}