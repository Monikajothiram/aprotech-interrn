package com.smartvault.security;

import com.smartvault.config.SecurityProperties;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.User;
import com.smartvault.repository.UserRepository;
import com.smartvault.service.AuditLogService;
import com.smartvault.util.RequestMetadataUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Component
public class AuthenticationEventsHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler, LogoutSuccessHandler {

    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final LoginAttemptService loginAttemptService;
    private final SecurityProperties securityProperties;

    public AuthenticationEventsHandler(UserRepository userRepository,
                                       AuditLogService auditLogService,
                                       LoginAttemptService loginAttemptService,
                                       SecurityProperties securityProperties) {
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.loginAttemptService = loginAttemptService;
        this.securityProperties = securityProperties;
    }

    @Override
    @Transactional
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        SmartVaultUserDetails principal = (SmartVaultUserDetails) authentication.getPrincipal();
        String ip = RequestMetadataUtil.extractIp(request);
        loginAttemptService.recordSuccess(principal.getEmail());
        loginAttemptService.recordSuccess("ip:" + ip);

        userRepository.findById(principal.getId()).ifPresent(user -> {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user.setLastLoginAt(Instant.now());
            userRepository.save(user);
            auditLogService.record(user, AuditAction.LOGIN_SUCCESS, "USER", user.getUserUuid(),
                    AuditResult.SUCCESS, "User logged in successfully.", request);
        });

        String target = principal.isAdmin() ? "/admin" : "/dashboard";
        response.sendRedirect(target);
    }

    @Override
    @Transactional
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String email = request.getParameter("username");
        String normalized = email == null ? "" : email.trim().toLowerCase();
        String ip = RequestMetadataUtil.extractIp(request);

        loginAttemptService.recordFailure("ip:" + ip);
        if (!normalized.isEmpty()) {
            loginAttemptService.recordFailure(normalized);
        }

        boolean locked = false;
        Optional<User> optUser = normalized.isEmpty() ? Optional.empty() : userRepository.findByEmailIgnoreCase(normalized);
        if (optUser.isPresent()) {
            User user = optUser.get();
            int nextAttempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(nextAttempts);
            if (nextAttempts >= securityProperties.getLoginMaxAttempts()) {
                user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(securityProperties.getLoginLockoutMinutes())));
                locked = true;
            }
            userRepository.save(user);
            auditLogService.record(user,
                    locked ? AuditAction.LOGIN_LOCKED : AuditAction.LOGIN_FAILURE,
                    "USER", user.getUserUuid(),
                    AuditResult.FAILURE,
                    locked ? "Account temporarily locked after repeated failed login attempts."
                           : "Failed login attempt.",
                    request);
        } else {
            auditLogService.record(null, normalized.isEmpty() ? "unknown" : normalized,
                    AuditAction.LOGIN_FAILURE, "USER", null, AuditResult.FAILURE,
                    "Failed login attempt for unrecognized account.",
                    ip, RequestMetadataUtil.extractUserAgent(request));
        }

        // Generic error message to avoid user enumeration
        response.sendRedirect("/login?error=true");
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request,
                                HttpServletResponse response,
                                Authentication authentication) throws IOException {
        if (authentication != null && authentication.getPrincipal() instanceof SmartVaultUserDetails principal) {
            auditLogService.record(principal.getId(), principal.getEmail(),
                    AuditAction.LOGOUT, "USER", principal.getUserUuid(),
                    AuditResult.SUCCESS, "User logged out.",
                    RequestMetadataUtil.extractIp(request), RequestMetadataUtil.extractUserAgent(request));
        }
        response.sendRedirect("/login?logout=true");
    }
}
