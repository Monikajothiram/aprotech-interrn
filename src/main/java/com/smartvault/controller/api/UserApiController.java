package com.smartvault.controller.api;

import com.smartvault.dto.*;
import com.smartvault.entity.User;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users & Profile", description = "Current user profile, preferences, password change, and controlled sharing lookup")
public class UserApiController {

    private final UserService userService;

    public UserApiController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user profile and storage quota")
    public UserDto me(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        return userService.getUserDto(principal.getId());
    }

    @PutMapping("/me")
    @Operation(summary = "Update user full name and UI preferences")
    public UserDto updateProfile(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                 @Valid @RequestBody UpdateProfileRequest request,
                                 HttpServletRequest httpRequest) {
        return userService.updateProfile(principal.getId(), request, httpRequest);
    }

    @PutMapping("/me/theme")
    @Operation(summary = "Persist light/dark theme preference")
    public ResponseEntity<Map<String, String>> updateTheme(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                           @RequestBody Map<String, String> payload) {
        String theme = "dark".equalsIgnoreCase(payload.get("theme")) ? "dark" : "light";
        userService.updateThemePreference(principal.getId(), theme);
        return ResponseEntity.ok(Map.of("theme", theme));
    }

    @PostMapping("/me/password")
    @Operation(summary = "Change current user's password")
    public ResponseEntity<Map<String, String>> changePassword(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                              @Valid @RequestBody ChangePasswordRequest request,
                                                              HttpServletRequest httpRequest) {
        userService.changePassword(principal.getId(), request, httpRequest);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    @GetMapping("/lookup")
    @Operation(summary = "Lookup an active user by exact email for document sharing")
    public ResponseEntity<UserLookupDto> lookupByEmail(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                       @RequestParam("email") String email) {
        return userService.lookupActiveUserByExactEmail(email, principal.getId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
