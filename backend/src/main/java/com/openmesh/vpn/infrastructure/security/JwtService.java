package com.openmesh.vpn.infrastructure.security;

import com.openmesh.vpn.application.ports.JwtTokenServicePort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import com.openmesh.vpn.domain.user.Role;
import com.openmesh.vpn.domain.user.UserAccount;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class JwtService implements JwtTokenServicePort {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String CLAIM_ROLES = "roles";
    private static final String BLACKLIST_PREFIX = "jwt:blacklist:";

    private final SecretKey key;
    private final StringRedisTemplate redis;

    public JwtService(@org.springframework.beans.factory.annotation.Value("${openmesh.auth.jwt-secret}") String configuredSecret,
                      StringRedisTemplate redis) {
        this.redis = redis;
        String secret = configuredSecret;
        if (secret == null || secret.isBlank()) {
            byte[] randomBytes = new byte[32];
            new SecureRandom().nextBytes(randomBytes);
            secret = Base64.getEncoder().encodeToString(randomBytes);
            log.warn("JWT_SECRET not configured — using an ephemeral random secret. "
                    + "All sessions will be invalidated on restart. Set JWT_SECRET in production.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String issueAccessToken(UserAccount user, Instant issuedAt, Duration ttl) {
        Set<String> roles = user.roles().stream().map(Role::name).collect(Collectors.toSet());
        Date expiry = Date.from(issuedAt.plus(ttl));
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.id().value().toString())
                .claim(CLAIM_ROLES, roles)
                .issuedAt(Date.from(issuedAt))
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    @Override
    public AccessTokenClaims parseAccessToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (isBlacklisted(claims.getId())) {
                throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Token revoked");
            }
            @SuppressWarnings("unchecked")
            Set<String> roles = claims.get(CLAIM_ROLES, java.util.ArrayList.class) == null
                    ? Set.of()
                    : Set.copyOf((java.util.List<String>) claims.get(CLAIM_ROLES));
            return new AccessTokenClaims(claims.getId(), claims.getSubject(), roles,
                    claims.getExpiration().toInstant());
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new DomainException(DomainErrorCode.UNAUTHORIZED, "Invalid or expired token");
        }
    }

    @Override
    public void blacklistJti(String jti, Duration ttl) {
        redis.opsForValue().set(BLACKLIST_PREFIX + jti, "1", ttl);
    }

    private boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redis.hasKey(BLACKLIST_PREFIX + jti));
    }
}