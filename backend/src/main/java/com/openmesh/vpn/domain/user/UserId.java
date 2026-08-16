package com.openmesh.vpn.domain.user;

import java.util.UUID;

public record UserId(UUID value) {

    public static UserId random() {
        return new UserId(UUID.randomUUID());
    }

    public static UserId from(UUID value) {
        return new UserId(value);
    }
}