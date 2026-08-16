package com.openmesh.vpn.domain.agent;

import java.util.UUID;

public record AgentId(UUID value) {

    public static AgentId random() {
        return new AgentId(UUID.randomUUID());
    }

    public static AgentId from(UUID value) {
        return new AgentId(value);
    }

    public static AgentId of(String value) {
        return new AgentId(UUID.fromString(value));
    }
}