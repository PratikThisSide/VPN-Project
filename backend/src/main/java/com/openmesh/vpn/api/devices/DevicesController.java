package com.openmesh.vpn.api.devices;

import com.openmesh.vpn.api.common.AuthenticatedPrincipal;
import com.openmesh.vpn.application.devices.DeviceService;
import com.openmesh.vpn.domain.device.Device;
import com.openmesh.vpn.domain.device.DeviceId;
import com.openmesh.vpn.domain.user.UserId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/devices")
public class DevicesController {

    private final DeviceService deviceService;

    public DevicesController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping
    public ResponseEntity<DeviceResponse> create(Authentication authentication,
                                                 @Valid @RequestBody CreateDeviceRequest request,
                                                 HttpServletRequest http) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        Device device = deviceService.create(new UserId(principal.userId()),
                new DeviceService.NewDevice(request.name(), request.platform(), request.publicKey())
                        .withContext(clientIp(http), http.getHeader("User-Agent")));
        return ResponseEntity.status(HttpStatus.CREATED).body(DeviceResponse.of(device));
    }

    @GetMapping
    public ResponseEntity<List<DeviceResponse>> list(Authentication authentication) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        List<DeviceResponse> devices = deviceService.list(new UserId(principal.userId()))
                .stream().map(DeviceResponse::of).toList();
        return ResponseEntity.ok(devices);
    }

    @GetMapping("/{deviceId}")
    public ResponseEntity<DeviceResponse> get(Authentication authentication,
                                              @PathVariable UUID deviceId) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(DeviceResponse.of(
                deviceService.get(new UserId(principal.userId()), DeviceId.from(deviceId))));
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<Void> revoke(Authentication authentication,
                                       @PathVariable UUID deviceId) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        deviceService.revoke(new UserId(principal.userId()), DeviceId.from(deviceId));
        return ResponseEntity.noContent().build();
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        return forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr();
    }

    public record CreateDeviceRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 30) String platform,
            @NotBlank @Size(max = 44) String publicKey) {
    }

    public record DeviceResponse(UUID id, String name, String platform, String publicKey,
                                 String status, Instant lastSeenAt, Instant createdAt,
                                 Instant updatedAt, Instant revokedAt) {

        static DeviceResponse of(Device device) {
            return new DeviceResponse(device.id().value(), device.name(), device.platform(),
                    device.publicKey(), device.status().name(), device.lastSeenAt(),
                    device.createdAt(), device.updatedAt(), device.revokedAt());
        }
    }
}