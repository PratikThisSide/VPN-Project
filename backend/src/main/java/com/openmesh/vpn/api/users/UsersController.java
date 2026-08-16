package com.openmesh.vpn.api.users;

import com.openmesh.vpn.application.users.AccountQueryService;
import com.openmesh.vpn.domain.user.UserId;
import com.openmesh.vpn.api.common.AuthenticatedPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UsersController {

    private final AccountQueryService accountQuery;

    public UsersController(AccountQueryService accountQuery) {
        this.accountQuery = accountQuery;
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfile> me(Authentication authentication) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(UserProfile.of(accountQuery.me(new UserId(principal.userId()))));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserProfile> updateMe(Authentication authentication,
                                                               @Valid @RequestBody UpdateProfileRequest request) {
        var principal = (AuthenticatedPrincipal) authentication.getPrincipal();
        var updated = accountQuery.updateProfile(new UserId(principal.userId()),
                new AccountQueryService.ProfileUpdate(request.displayName(), request.telemetryEnabled()));
        return ResponseEntity.ok(UserProfile.of(updated));
    }

    public record UpdateProfileRequest(
            @Size(max = 100) String displayName,
            Boolean telemetryEnabled) {
    }
}