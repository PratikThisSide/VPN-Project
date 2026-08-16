package com.openmesh.vpn.application.nodes;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.node.NodeStatus;

import java.util.List;

public final class NodeRequests {

    private NodeRequests() {
    }

    public record NewNode(
            String name,
            String countryCode,
            String region,
            String city,
            String provider,
            String publicIp,
            String endpoint,
            String publicKey,
            String interfaceName,
            String subnetCidr,
            List<String> dnsServers,
            int capacityMaxPeers
    ) {
        public NewNode {
            capacityMaxPeers = capacityMaxPeers <= 0 ? 250 : capacityMaxPeers;
            interfaceName = interfaceName == null || interfaceName.isBlank() ? "wg0" : interfaceName;
            dnsServers = dnsServers == null || dnsServers.isEmpty()
                    ? List.of("10.100.0.1") : List.copyOf(dnsServers);
        }
    }

    public record UpdateNode(
            String name,
            String countryCode,
            String region,
            String city,
            String publicIp,
            String endpoint,
            Integer capacityMaxPeers
    ) {
    }

    public enum NodeAction {
        ACTIVATE(NodeStatus.ACTIVE),
        DRAIN(NodeStatus.DRAINING),
        OFFLINE(NodeStatus.OFFLINE),
        DECOMMISSION(NodeStatus.DECOMMISSIONED);

        private final NodeStatus target;

        NodeAction(NodeStatus target) {
            this.target = target;
        }

        public NodeStatus target() {
            return target;
        }

        public static NodeAction parse(String value) {
            try {
                return valueOf(value.toUpperCase());
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                        "Unknown node action: " + value);
            }
        }
    }
}