package com.openmesh.vpn.domain.device;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.common.TimeSource;
import com.openmesh.vpn.domain.user.UserId;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceTest {

    private static final Instant NOW = TimeSource.system().now();
    private static final String PUBLIC_KEY = "tC6PqQ4cWxp10PTayWWT0hiFmSJQ4sxjBmGx4QGXekE=";

    @Test
    void createdDeviceIsActive() {
        Device device = new Device(DeviceId.random(), UserId.random(), "phone", "android",
                PUBLIC_KEY, DeviceStatus.ACTIVE, null, NOW, NOW, null);

        assertThat(device.isActive()).isTrue();
    }

    @Test
    void revokeMovesToRevokedWithTimestamp() {
        Device device = new Device(DeviceId.random(), UserId.random(), "phone", "android",
                PUBLIC_KEY, DeviceStatus.ACTIVE, null, NOW, NOW, null);

        Device revoked = device.revoke(NOW.plusSeconds(1));

        assertThat(revoked.status()).isEqualTo(DeviceStatus.REVOKED);
        assertThat(revoked.revokedAt()).isEqualTo(NOW.plusSeconds(1));
        assertThat(revoked.isActive()).isFalse();
    }

    @Test
    void revokingTwiceIsRejected() {
        Device device = new Device(DeviceId.random(), UserId.random(), "phone", "android",
                PUBLIC_KEY, DeviceStatus.ACTIVE, null, NOW, NOW, null).revoke(NOW);

        assertThatThrownBy(() -> device.revoke(NOW))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.RESOURCE_CONFLICT));
    }

    @Test
    void malformedPublicKeyIsRejected() {
        assertThatThrownBy(() -> new Device(DeviceId.random(), UserId.random(), "phone", "android",
                "not-a-key", DeviceStatus.ACTIVE, null, NOW, NOW, null))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).code())
                        .isEqualTo(DomainErrorCode.VALIDATION_FAILED));
    }

    @Test
    void blankNameOrPlatformIsRejected() {
        assertThatThrownBy(() -> new Device(DeviceId.random(), UserId.random(), "  ", "android",
                PUBLIC_KEY, DeviceStatus.ACTIVE, null, NOW, NOW, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Device(DeviceId.random(), UserId.random(), "phone", "",
                PUBLIC_KEY, DeviceStatus.ACTIVE, null, NOW, NOW, null))
                .isInstanceOf(DomainException.class);
    }
}