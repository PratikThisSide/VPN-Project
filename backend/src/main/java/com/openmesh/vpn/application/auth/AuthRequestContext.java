package com.openmesh.vpn.application.auth;

public record AuthRequestContext(String ipAddress, String userAgent) {

    public static AuthRequestContext anonymous() {
        return new AuthRequestContext(null, null);
    }
}