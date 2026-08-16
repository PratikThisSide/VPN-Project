package com.openmesh.vpn.domain.common;

import org.springframework.util.Assert;

import java.util.Map;

public class DomainException extends RuntimeException {

    private final DomainErrorCode code;
    private final Map<String, Object> properties;

    public DomainException(DomainErrorCode code, String message) {
        this(code, message, Map.of());
    }

    public DomainException(DomainErrorCode code, String message, Map<String, Object> properties) {
        super(message);
        Assert.notNull(code, "code must not be null");
        this.code = code;
        this.properties = Map.copyOf(properties);
    }

    public DomainErrorCode code() {
        return code;
    }

    public Map<String, Object> properties() {
        return properties;
    }
}