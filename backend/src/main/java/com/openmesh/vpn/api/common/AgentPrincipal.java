package com.openmesh.vpn.api.common;

import java.util.UUID;

/**
 * Authenticated principal for node agents (non-browser credentials).
 */
public record AgentPrincipal(UUID agentId, UUID nodeId) {
}