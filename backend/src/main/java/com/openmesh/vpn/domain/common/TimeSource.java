package com.openmesh.vpn.domain.common;

import java.time.Instant;
import java.time.LocalDateTime;

public interface TimeSource {

    Instant now();

    LocalDateTime nowLocal();

    static TimeSource system() {
        return new TimeSource() {
            @Override
            public Instant now() {
                return Instant.now();
            }

            @Override
            public LocalDateTime nowLocal() {
                return LocalDateTime.now();
            }
        };
    }
}