package com.openmesh.vpn.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "openmesh")
public record OpenMeshProperties(
        Cors cors,
        SecurityHeaders securityHeaders
) {

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    public record SecurityHeaders(boolean enabled) {
    }
}