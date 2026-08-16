package com.openmesh.vpn.api.common;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import org.springframework.http.HttpStatus;

import java.util.Map;

final class ErrorStatusMapper {

    private static final Map<DomainErrorCode, HttpStatus> MAPPING = Map.of(
            DomainErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
            DomainErrorCode.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND,
            DomainErrorCode.RESOURCE_CONFLICT, HttpStatus.CONFLICT,
            DomainErrorCode.UNAUTHORIZED, HttpStatus.UNAUTHORIZED,
            DomainErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN,
            DomainErrorCode.RATE_LIMITED, HttpStatus.TOO_MANY_REQUESTS,
            DomainErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR,
            DomainErrorCode.SERVICE_UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE
    );

    private ErrorStatusMapper() {
    }

    static HttpStatus of(DomainErrorCode code) {
        return MAPPING.getOrDefault(code, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}