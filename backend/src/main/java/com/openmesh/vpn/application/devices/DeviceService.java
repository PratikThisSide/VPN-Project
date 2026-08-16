package com.openmesh.vpn.application.devices;

import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.application.ports.DeviceRepositoryPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.device.Device;
import com.openmesh.vpn.domain.device.DeviceId;
import com.openmesh.vpn.domain.device.DeviceStatus;
import com.openmesh.vpn.domain.user.UserId;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class DeviceService {

    private final DeviceRepositoryPort devices;
    private final AuditPort audit;
    private final TimeSource timeSource;
    private final MeterRegistry meters;

    public DeviceService(DeviceRepositoryPort devices, AuditPort audit,
                         TimeSource timeSource, MeterRegistry meters) {
        this.devices = devices;
        this.audit = audit;
        this.timeSource = timeSource;
        this.meters = meters;
    }

    @Transactional
    public Device create(UserId owner, NewDevice request) {
        if (devices.findByPublicKey(request.publicKey()).isPresent()) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT,
                    "A device with this public key already exists");
        }
        var createdAt = timeSource.now();
        Device device = new Device(DeviceId.random(), owner, request.name(), request.platform(),
                request.publicKey(), DeviceStatus.ACTIVE,
                null, createdAt, createdAt, null);
        Device saved = devices.save(device);
        audit.record(new AuditEvent(owner.value(), "USER", "DEVICE_CREATED", "DEVICE",
                saved.id().value(), request.ipAddress(), request.userAgent(),
                AuditEvent.Outcome.SUCCESS, Map.of(), timeSource.now()));
        meters.counter("device.creation", "outcome", "success").increment();
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Device> list(UserId owner) {
        return devices.findByOwner(owner);
    }

    @Transactional(readOnly = true)
    public Device get(UserId owner, DeviceId deviceId) {
        return devices.findByIdAndOwner(deviceId, owner)
                .orElseThrow(() -> new DomainException(DomainErrorCode.RESOURCE_NOT_FOUND,
                        "Device not found"));
    }

    @Transactional
    public Device revoke(UserId owner, DeviceId deviceId) {
        Device device = get(owner, deviceId);
        Device revoked = devices.save(device.revoke(timeSource.now()));
        audit.record(new AuditEvent(owner.value(), "USER", "DEVICE_REVOKED", "DEVICE",
                revoked.id().value(), null, null, AuditEvent.Outcome.SUCCESS,
                Map.of(), timeSource.now()));
        meters.counter("device.revocation", "outcome", "success").increment();
        return revoked;
    }

    public record NewDevice(String name, String platform, String publicKey,
                            String ipAddress, String userAgent) {

        public NewDevice(String name, String platform, String publicKey) {
            this(name, platform, publicKey, null, null);
        }

        public NewDevice withContext(String ipAddress, String userAgent) {
            return new NewDevice(name, platform, publicKey, ipAddress, userAgent);
        }
    }
}