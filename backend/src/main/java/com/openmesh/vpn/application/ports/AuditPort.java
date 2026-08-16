package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.application.audit.AuditEvent;

public interface AuditPort {

    void record(AuditEvent event);
}