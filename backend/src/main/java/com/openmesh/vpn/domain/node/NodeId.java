package com.openmesh.vpn.domain.node;

import java.util.UUID;

public record NodeId(UUID value) {

    public static NodeId random() {
        return new NodeId(UUID.randomUUID());
    }

    public static NodeId from(UUID value) {
        return new NodeId(value);
    }

    public static NodeId of(String value) {
        return new NodeId(UUID.fromString(value));
    }
}