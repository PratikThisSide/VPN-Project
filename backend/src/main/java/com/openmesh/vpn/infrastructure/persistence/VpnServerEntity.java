package com.openmesh.vpn.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "vpn_servers")
public class VpnServerEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "country_code", nullable = false)
    private String countryCode;

    @Column(nullable = false)
    private String region;

    private String city;

    @Column(nullable = false)
    private String provider;

    @Column(name = "public_ip", nullable = false)
    private String publicIp;

    @Column(nullable = false)
    private String endpoint;

    @Column(name = "wireguard_public_key", nullable = false)
    private String publicKey;

    @Column(name = "interface_name", nullable = false)
    private String interfaceName;

    @Column(name = "subnet_cidr", nullable = false)
    private String subnetCidr;

    @Column(name = "dns_servers", nullable = false)
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> dnsServers;

    @Column(nullable = false)
    private String status;

    @Column(name = "capacity_max_peers", nullable = false)
    private int capacityMaxPeers;

    @Column(name = "agent_last_seen_at")
    private Instant lastHeartbeatAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VpnServerEntity() {
    }

    public VpnServerEntity(UUID id, String name, String countryCode, String region, String city,
                           String provider, String publicIp, String endpoint, String publicKey,
                           String interfaceName, String subnetCidr, List<String> dnsServers,
                           String status, int capacityMaxPeers, Instant lastHeartbeatAt,
                           Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.countryCode = countryCode;
        this.region = region;
        this.city = city;
        this.provider = provider;
        this.publicIp = publicIp;
        this.endpoint = endpoint;
        this.publicKey = publicKey;
        this.interfaceName = interfaceName;
        this.subnetCidr = subnetCidr;
        this.dnsServers = dnsServers;
        this.status = status;
        this.capacityMaxPeers = capacityMaxPeers;
        this.lastHeartbeatAt = lastHeartbeatAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getRegion() {
        return region;
    }

    public String getCity() {
        return city;
    }

    public String getProvider() {
        return provider;
    }

    public String getPublicIp() {
        return publicIp;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getPublicKey() {
        return publicKey;
    }

    public String getInterfaceName() {
        return interfaceName;
    }

    public String getSubnetCidr() {
        return subnetCidr;
    }

    public List<String> getDnsServers() {
        return dnsServers;
    }

    public String getStatus() {
        return status;
    }

    public int getCapacityMaxPeers() {
        return capacityMaxPeers;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}