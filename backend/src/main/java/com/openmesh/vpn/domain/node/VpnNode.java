package com.openmesh.vpn.domain.node;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;

import java.time.Instant;
import java.util.List;

public record VpnNode(
        NodeId id,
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
        NodeStatus status,
        int capacityMaxPeers,
        Instant lastHeartbeatAt,
        Instant createdAt,
        Instant updatedAt
) {

    private static final int PUBLIC_KEY_LENGTH = 44;

    public VpnNode {
        if (name == null || name.isBlank() || name.length() > 100) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Node name must be 1-100 characters");
        }
        if (countryCode == null || !countryCode.matches("^[A-Z]{2}$")) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Country code must be a two-letter ISO code");
        }
        if (region == null || region.isBlank() || region.length() > 100) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Region must be 1-100 characters");
        }
        if (city != null && city.length() > 100) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "City must be at most 100 characters");
        }
        if (provider == null || provider.isBlank() || provider.length() > 50) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Provider must be 1-50 characters");
        }
        if (publicIp == null || publicIp.isBlank() || publicIp.length() > 64) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Public IP must be 1-64 characters");
        }
        if (endpoint == null || endpoint.isBlank() || endpoint.length() > 255) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Endpoint must be 1-255 characters");
        }
        if (publicKey == null || publicKey.length() != PUBLIC_KEY_LENGTH
                || !publicKey.matches("^[A-Za-z0-9+/]{43}=$")) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "WireGuard public key must be a 44-character base64 key");
        }
        if (interfaceName == null || interfaceName.isBlank() || interfaceName.length() > 15) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Interface name must be 1-15 characters");
        }
        if (subnetCidr == null || subnetCidr.isBlank() || subnetCidr.length() > 64) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Subnet CIDR must be 1-64 characters");
        }
        if (status == null) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Status must not be null");
        }
        if (capacityMaxPeers < 1 || capacityMaxPeers > 65535) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Capacity must be between 1 and 65535");
        }
        dnsServers = dnsServers == null ? List.of() : List.copyOf(dnsServers);
    }

    public VpnNode transitionTo(NodeStatus target, Instant at) {
        NodeStateMachine.requireTransition(status, target);
        return new VpnNode(id, name, countryCode, region, city, provider, publicIp, endpoint,
                publicKey, interfaceName, subnetCidr, dnsServers, target, capacityMaxPeers,
                lastHeartbeatAt, createdAt, at);
    }

    /**
     * Applies an inbound heartbeat. A node becomes/re-enters ACTIVE only from
     * PROVISIONING or OFFLINE; other states simply record the heartbeat timestamp.
     */
    public VpnNode markHeartbeat(Instant at) {
        NodeStatus target;
        if (status == NodeStatus.PROVISIONING || status == NodeStatus.OFFLINE) {
            target = NodeStatus.ACTIVE;
        } else {
            target = status;
        }
        return new VpnNode(id, name, countryCode, region, city, provider, publicIp, endpoint,
                publicKey, interfaceName, subnetCidr, dnsServers, target, capacityMaxPeers,
                at, createdAt, at);
    }

    public VpnNode withUpdated(String name, String countryCode, String region, String city,
                               String publicIp, String endpoint, Integer capacityMaxPeers,
                               Instant at) {
        return new VpnNode(id,
                name == null ? this.name : name,
                countryCode == null ? this.countryCode : countryCode,
                region == null ? this.region : region,
                city == null ? this.city : city,
                provider,
                publicIp == null ? this.publicIp : publicIp,
                endpoint == null ? this.endpoint : endpoint,
                publicKey, interfaceName, subnetCidr, dnsServers, status,
                capacityMaxPeers == null ? this.capacityMaxPeers : capacityMaxPeers,
                lastHeartbeatAt, createdAt, at);
    }
}