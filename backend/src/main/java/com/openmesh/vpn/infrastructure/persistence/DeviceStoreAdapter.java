package com.openmesh.vpn.infrastructure.persistence;

import com.openmesh.vpn.application.ports.DeviceRepositoryPort;
import com.openmesh.vpn.domain.device.Device;
import com.openmesh.vpn.domain.device.DeviceId;
import com.openmesh.vpn.domain.device.DeviceStatus;
import com.openmesh.vpn.domain.user.UserId;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
public class DeviceStoreAdapter implements DeviceRepositoryPort {

    private final DeviceJpaRepository repository;

    public DeviceStoreAdapter(DeviceJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Device save(Device device) {
        DeviceEntity entity = new DeviceEntity(device.id().value(), device.userId().value(),
                device.name(), device.platform(), device.publicKey(), device.status().name(),
                device.lastSeenAt(), device.createdAt(), device.updatedAt(), device.revokedAt());
        return toDomain(repository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Device> findById(DeviceId deviceId) {
        return repository.findById(deviceId.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Device> findByIdAndOwner(DeviceId deviceId, UserId userId) {
        return repository.findByIdAndUserId(deviceId.value(), userId.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Device> findByPublicKey(String publicKey) {
        return repository.findByPublicKey(publicKey).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Device> findByOwner(UserId userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId.value())
                .stream().map(this::toDomain).toList();
    }

    private Device toDomain(DeviceEntity e) {
        return new Device(DeviceId.from(e.getId()), UserId.from(e.getUserId()), e.getName(),
                e.getPlatform(), e.getPublicKey(), DeviceStatus.valueOf(e.getStatus()),
                e.getLastSeenAt(), e.getCreatedAt(), e.getUpdatedAt(), e.getRevokedAt());
    }
}