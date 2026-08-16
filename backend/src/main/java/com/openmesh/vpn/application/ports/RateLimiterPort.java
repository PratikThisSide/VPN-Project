package com.openmesh.vpn.application.ports;

public interface RateLimiterPort {

    boolean allow(String bucketKey, int maxPerMinute);
}