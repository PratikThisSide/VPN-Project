package com.openmesh.vpn.api.admin;

import com.openmesh.vpn.application.ports.UserRepositoryPort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepositoryPort users;

    public AdminController(UserRepositoryPort users) {
        this.users = users;
    }

    @GetMapping("/dashboard/summary")
    public DashboardSummary summary() {
        return new DashboardSummary(users.countActiveUsers(), activeDevicesPlaceholder());
    }

    private static long activeDevicesPlaceholder() {
        return 0;
    }

    public record DashboardSummary(long activeUsers, long activeDevices) {
    }
}