package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.device.Device;
import com.openmesh.vpn.domain.device.DeviceId;
import com.openmesh.vpn.domain.user.UserId;

import java.util.List;
import java.util.Optional;

public interface DeviceRepositoryPort {

    Device save(Device device);

    Optional<Device> findById(DeviceId deviceId);

    Optional<Device> findByIdAndOwner(DeviceId deviceId, UserId userId);

    Optional<Device> findByPublicKey(String publicKey);

    List<Device> findByOwner(UserId userId);
}