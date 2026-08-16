package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.application.auth.RefreshTokenData;
import com.openmesh.vpn.domain.user.UserId;

import java.util.Optional;

public interface RefreshTokenStorePort {

    void save(RefreshTokenData token);

    Optional<RefreshTokenData> findByHash(String tokenHash);

    void revoke(RefreshTokenData token);

    void revokeFamily(String familyId);

    void revokeAllForUser(UserId userId);

    void deleteExpired();
}