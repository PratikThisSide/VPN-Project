package com.openmesh.vpn.domain.device;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.user.UserId;

import java.time.Instant;

public record Device(
        DeviceId id,
        UserId userId,
        String name,
        String platform,
        String publicKey,
        DeviceStatus status,
        Instant lastSeenAt,
        Instant createdAt,
        Instant updatedAt,
        Instant revokedAt
) {

    private static final int PUBLIC_KEY_LENGTH = 44;

    public Device {
        if (name == null || name.isBlank() || name.length() > 100) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Device name must be 1-100 characters");
        }
        if (platform == null || platform.isBlank() || platform.length() > 30) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Platform must be 1-30 characters");
        }
        validatePublicKey(publicKey);
        if (status == null) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED, "Status must not be null");
        }
    }

    public boolean isActive() {
        return status == DeviceStatus.ACTIVE;
    }

    public Device revoke(Instant at) {
        if (status == DeviceStatus.REVOKED) {
            throw new DomainException(DomainErrorCode.RESOURCE_CONFLICT, "Device already revoked");
        }
        return new Device(id, userId, name, platform, publicKey, DeviceStatus.REVOKED,
                lastSeenAt, createdAt, at, at);
    }

    public static void validatePublicKey(String publicKey) {
        if (publicKey == null || publicKey.length() != PUBLIC_KEY_LENGTH
                || !publicKey.matches("^[A-Za-z0-9+/]{43}=$")) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Public key must be a 44-character base64 WireGuard key");
        }
    }
}