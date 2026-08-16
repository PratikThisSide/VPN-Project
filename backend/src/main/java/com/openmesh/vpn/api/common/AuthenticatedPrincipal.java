package com.openmesh.vpn.api.common;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedPrincipal(UUID userId, Set<String> roles, String jti) {
}