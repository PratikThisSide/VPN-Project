package com.openmesh.vpn.infrastructure.web;

import com.openmesh.vpn.application.ports.RateLimiterPort;
import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.net.URI;
import java.nio.charset.StandardCharsets;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final String AUTH_PREFIX = "/api/v1/auth/";

    private final RateLimiterPort rateLimiter;
    private final int authMaxPerMinute;
    private final int apiMaxPerMinute;
    private final MappingJackson2HttpMessageConverter converter;

    public RateLimitInterceptor(RateLimiterPort rateLimiter,
                                @Value("${openmesh.rate-limit.auth-max-per-minute}") int authMaxPerMinute,
                                @Value("${openmesh.rate-limit.api-max-per-minute}") int apiMaxPerMinute,
                                Jackson2ObjectMapperBuilder objectMapperBuilder) {
        this.rateLimiter = rateLimiter;
        this.authMaxPerMinute = authMaxPerMinute;
        this.apiMaxPerMinute = apiMaxPerMinute;
        this.converter = new MappingJackson2HttpMessageConverter(objectMapperBuilder.build());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = request.getRequestURI();
        if (!(path.startsWith("/api/v1/"))) {
            return true;
        }

        String ip = clientIp(request);
        boolean isAuth = path.startsWith(AUTH_PREFIX);
        String bucket = isAuth
                ? "auth:" + ip
                : "api:" + ip + ":" + authenticatedUser(request);
        int limit = isAuth ? authMaxPerMinute : apiMaxPerMinute;

        if (!rateLimiter.allow(bucket, limit)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            String body = """
                    {"type":"%s","title":"%s","status":429,"detail":"%s","traceId":"%s"}
                    """.formatted(
                    URI.create("https://openmesh.vpn/errors/rate_limited"), "RATE_LIMITED",
                    "Too many requests", org.slf4j.MDC.get("traceId"));
            response.getWriter().write(body);
            return false;
        }
        return true;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private static String authenticatedUser(HttpServletRequest request) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext()
                .getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof com.openmesh.vpn.api.common.AuthenticatedPrincipal p) {
            return p.userId().toString();
        }
        return "anon";
    }
}