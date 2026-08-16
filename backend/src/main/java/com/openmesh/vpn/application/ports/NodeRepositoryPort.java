package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.node.NodeId;
import com.openmesh.vpn.domain.node.NodeStatus;
import com.openmesh.vpn.domain.node.VpnNode;

import java.util.List;
import java.util.Optional;

public interface NodeRepositoryPort {

    VpnNode save(VpnNode node);

    Optional<VpnNode> findById(NodeId nodeId);

    Optional<VpnNode> findByEndpoint(String endpoint);

    List<VpnNode> findAll();

    List<VpnNode> findByStatus(NodeStatus status);
}