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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceServiceTest {

    private static final String PUBLIC_KEY = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=";
    private static final UserId OWNER = UserId.random();
    private static final UserId OTHER = UserId.random();
    private static final Instant NOW = TimeSource.system().now();

    @Mock
    private DeviceRepositoryPort devices;

    @Mock
    private AuditPort audit;

    private DeviceService service;

    @BeforeEach
    void setUp() {
        service = new DeviceService(devices, audit, TimeSource.system(), new SimpleMeterRegistry());
    }

    @Test
    void createReturnsActiveDeviceForOwner() {
        when(devices.findByPublicKey(PUBLIC_KEY)).thenReturn(Optional.empty());
        when(devices.save(any(Device.class))).thenAnswer(inv -> inv.getArgument(0));

        Device device = service.create(OWNER, new DeviceService.NewDevice("phone", "android", PUBLIC_KEY));

        assertThat(device.userId()).isEqualTo(OWNER);
        assertThat(device.status()).isEqualTo(DeviceStatus.ACTIVE);
        assertThat(device.revokedAt()).isNull();
        verify(audit).record(any(AuditEvent.class));
    }

    @Test
    void createWithDuplicatePublicKeyIsRejected() {
        when(devices.findByPublicKey(PUBLIC_KEY)).thenReturn(Optional.of(
                new Device(DeviceId.random(), OTHER, "phone", "android", PUBLIC_KEY,
                        DeviceStatus.ACTIVE, null, NOW, NOW, null)));

        assertThatThrownBy(() -> service.create(OWNER,
                new DeviceService.NewDevice("phone", "android", PUBLIC_KEY)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_CONFLICT));
    }

    @Test
    void getUserCanReadOwnDevice() {
        Device own = new Device(DeviceId.random(), OWNER, "phone", "android", PUBLIC_KEY,
                DeviceStatus.ACTIVE, null, NOW, NOW, null);
        when(devices.findByIdAndOwner(eq(own.id()), eq(OWNER))).thenReturn(Optional.of(own));

        assertThat(service.get(OWNER, own.id())).isEqualTo(own);
    }

    @Test
    void getUserCannotReadAnotherUsersDevice() {
        Device other = new Device(DeviceId.random(), OTHER, "phone", "android", PUBLIC_KEY,
                DeviceStatus.ACTIVE, null, NOW, NOW, null);
        when(devices.findByIdAndOwner(eq(other.id()), eq(OWNER))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(OWNER, other.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_NOT_FOUND));
    }

    @Test
    void revokeOwnDeviceOnly() {
        Device own = new Device(DeviceId.random(), OWNER, "phone", "android", PUBLIC_KEY,
                DeviceStatus.ACTIVE, null, NOW, NOW, null);
        when(devices.findByIdAndOwner(eq(own.id()), eq(OWNER))).thenReturn(Optional.of(own));
        when(devices.save(any(Device.class))).thenAnswer(inv -> inv.getArgument(0));

        Device revoked = service.revoke(OWNER, own.id());

        assertThat(revoked.status()).isEqualTo(DeviceStatus.REVOKED);
        verify(devices).save(argThat(d -> d.status() == DeviceStatus.REVOKED));
    }

    @Test
    void revokeAnotherUsersDeviceFailsWithNotFound() {
        Device other = new Device(DeviceId.random(), OTHER, "phone", "android", PUBLIC_KEY,
                DeviceStatus.ACTIVE, null, NOW, NOW, null);
        when(devices.findByIdAndOwner(eq(other.id()), eq(OWNER))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revoke(OWNER, other.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_NOT_FOUND));
    }

    @Test
    void listReturnsOnlyOwnDevices() {
        Device own = new Device(DeviceId.random(), OWNER, "phone", "android", PUBLIC_KEY,
                DeviceStatus.ACTIVE, null, NOW, NOW, null);
        when(devices.findByOwner(OWNER)).thenReturn(List.of(own));

        List<Device> result = service.list(OWNER);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).userId()).isEqualTo(OWNER);
    }
}