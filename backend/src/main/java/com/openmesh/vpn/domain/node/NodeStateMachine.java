package com.openmesh.vpn.domain.node;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic node lifecycle.
 *
 * <pre>
 * PROVISIONING ──► ACTIVE ──► DRAINING ──► OFFLINE ──► DECOMMISSIONED
 *      │            │  ▲          │                      ▲
 *      │            │  └──────────┴──────────────────────┘
 *      └────────────┴─────────────┴──────────────────────┘ (terminal)
 * </pre>
 *
 * Operational transitions supported:
 *   PROVISIONING -> ACTIVE | OFFLINE | DECOMMISSIONED
 *   ACTIVE       -> DRAINING | OFFLINE | DECOMMISSIONED
 *   DRAINING     -> OFFLINE | DECOMMISSIONED
 *   OFFLINE      -> ACTIVE | DECOMMISSIONED
 *   DECOMMISSIONED -> (terminal)
 */
public final class NodeStateMachine {

    private static final Map<NodeStatus, Set<NodeStatus>> TRANSITIONS = new EnumMap<>(NodeStatus.class);

    static {
        TRANSITIONS.put(NodeStatus.PROVISIONING, EnumSet.of(
                NodeStatus.ACTIVE, NodeStatus.OFFLINE, NodeStatus.DECOMMISSIONED));
        TRANSITIONS.put(NodeStatus.ACTIVE, EnumSet.of(
                NodeStatus.DRAINING, NodeStatus.OFFLINE, NodeStatus.DECOMMISSIONED));
        TRANSITIONS.put(NodeStatus.DRAINING, EnumSet.of(
                NodeStatus.OFFLINE, NodeStatus.DECOMMISSIONED));
        TRANSITIONS.put(NodeStatus.OFFLINE, EnumSet.of(
                NodeStatus.ACTIVE, NodeStatus.DECOMMISSIONED));
        TRANSITIONS.put(NodeStatus.DECOMMISSIONED, EnumSet.noneOf(NodeStatus.class));
    }

    private NodeStateMachine() {
    }

    public static boolean canTransition(NodeStatus from, NodeStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return TRANSITIONS.getOrDefault(from, EnumSet.noneOf(NodeStatus.class)).contains(to);
    }

    public static void requireTransition(NodeStatus from, NodeStatus to) {
        if (!canTransition(from, to)) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT,
                    "Invalid state transition " + from + " -> " + to);
        }
    }
}