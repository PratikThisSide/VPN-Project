package com.openmesh.vpn.infrastructure.security;

import com.openmesh.vpn.api.common.AgentPrincipal;
import com.openmesh.vpn.application.audit.AuditEvent;
import com.openmesh.vpn.application.auth.TokenFactory;
import com.openmesh.vpn.application.ports.AgentIdentityRepositoryPort;
import com.openmesh.vpn.application.ports.AuditPort;
import com.openmesh.vpn.domain.agent.AgentIdentity;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Authenticates node agents on /api/v1/agent/** using the dedicated agent
 * credential (SHA-256 hashed at rest). Browser JWTs are never accepted here.
 * Failed agent authentication attempts are audited and counted.
 */
@Component
public class AgentAuthenticationFilter extends OncePerRequestFilter {

    private static final String AGENT_PATH = "/api/v1/agent/";

    private final AgentIdentityRepositoryPort agentIdentities;
    private final AuditPort audit;
    private final MeterRegistry meters;

    public AgentAuthenticationFilter(AgentIdentityRepositoryPort agentIdentities,
                                     AuditPort audit, MeterRegistry meters) {
        this.agentIdentities = agentIdentities;
        this.audit = audit;
        this.meters = meters;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(AGENT_PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(JwtAuthenticationFilter.BEARER_PREFIX)) {
            String credential = header.substring(JwtAuthenticationFilter.BEARER_PREFIX.length());
            Optional<AgentIdentity> maybeIdentity =
                    agentIdentities.findByTokenHash(TokenFactory.sha256Hex(credential));

            if (maybeIdentity.isEmpty()) {
                authFailure(request, "invalid_credential");
            } else if (!maybeIdentity.get().isActive()) {
                authFailure(request, "revoked");
            } else {
                AgentIdentity identity = maybeIdentity.get();
                var principal = new AgentPrincipal(identity.id().value(), identity.nodeId().value());
                var authorities = List.of(new SimpleGrantedAuthority("ROLE_AGENT"));
                var authentication = new UsernamePasswordAuthenticationToken(
                        principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authFailure(HttpServletRequest request, String reason) {
        audit.record(new AuditEvent(null, "AGENT", "AGENT_AUTH_FAILURE", "AGENT",
                null, request.getRemoteAddr(), request.getHeader("User-Agent"),
                AuditEvent.Outcome.FAILURE, Map.of("reason", reason,
                "path", request.getRequestURI()), java.time.Instant.now()));
        meters.counter("agent.auth.failure", "reason", reason).increment();
    }
}