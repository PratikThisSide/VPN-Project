package com.openmesh.vpn.application.nodes;

import com.openmesh.vpn.application.ports.NodeRepositoryPort;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

/**
 * Periodically marks nodes whose heartbeat is stale as OFFLINE.
 * Configurable via openmesh.node.* properties; disabled when stale-detection is off.
 */
@Service
public class ScheduledNodeStaleDetector {

    private static final Logger log = LoggerFactory.getLogger(ScheduledNodeStaleDetector.class);

    private final NodeRepositoryPort nodes;
    private final NodeService nodeService;
    private final TimeSource timeSource;
    private final boolean enabled;
    private final Duration staleAfter;

    public ScheduledNodeStaleDetector(NodeRepositoryPort nodes, NodeService nodeService,
                                      TimeSource timeSource,
                                      @Value("${openmesh.node.stale-detection-enabled:true}") boolean enabled,
                                      @Value("${openmesh.node.stale-after:PT10M}") Duration staleAfter) {
        this.nodes = nodes;
        this.nodeService = nodeService;
        this.timeSource = timeSource;
        this.enabled = enabled;
        this.staleAfter = staleAfter;
    }

    @Scheduled(fixedDelayString = "${openmesh.node.stale-check-ms:60000}")
    @Transactional
    public void markStaleNodesOffline() {
        if (!enabled || staleAfter == null || staleAfter.isZero() || staleAfter.isNegative()) {
            return;
        }
        var cutoff = timeSource.now().minus(staleAfter);
        for (VpnNode node : nodes.findByStatus(NodeStatus.ACTIVE)) {
            if (node.lastHeartbeatAt() == null || node.lastHeartbeatAt().isBefore(cutoff)) {
                log.info("node {} has no heartbeat since {}, marking OFFLINE",
                        node.id().value(), node.lastHeartbeatAt());
                nodeService.transition(null, node.id(), NodeStatus.OFFLINE);
            }
        }
    }
}