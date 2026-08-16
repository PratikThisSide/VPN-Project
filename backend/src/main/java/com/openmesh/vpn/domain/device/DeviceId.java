package com.openmesh.vpn.domain.device;

import java.util.UUID;

public record DeviceId(UUID value) {

    public static DeviceId random() {
        return new DeviceId(UUID.randomUUID());
    }

    public static DeviceId from(UUID value) {
        return new DeviceId(value);
    }

    public static DeviceId of(String value) {
        return new DeviceId(UUID.fromString(value));
    }
}