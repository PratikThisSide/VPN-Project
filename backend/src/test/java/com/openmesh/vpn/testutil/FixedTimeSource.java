package com.openmesh.vpn.testutil;

import com.openmesh.vpn.domain.common.TimeSource;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public final class FixedTimeSource implements TimeSource {

    private final Instant now;

    public FixedTimeSource(Instant now) {
        this.now = now;
    }

    @Override
    public Instant now() {
        return now;
    }

    @Override
    public LocalDateTime nowLocal() {
        return LocalDateTime.ofInstant(now, ZoneOffset.UTC);
    }
}