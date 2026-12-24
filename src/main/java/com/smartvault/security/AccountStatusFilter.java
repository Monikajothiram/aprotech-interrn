package com.smartvault.security;

import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.User;
import com.smartvault.repository.UserRepository;
import com.smartvault.service.AuditLogService;
import com.smartvault.util.RequestMetadataUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Blocks login requests while IP/email is temporarily rate-limited, and immediately
 * invalidates existing sessions if an administrator deactivates a user's account.
 */
@Component
public class AccountStatusFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;
    private final LoginAttemptService loginAttemptService;
    private final AuditLogService auditLogService;

    public AccountStatusFilter(UserRepository userRepository,
                               LoginAttemptService loginAttemptService,
                               AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.loginAttemptService = loginAttemptService;
        this.auditLogService = auditLogService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        // Check rate limiting on login POST
        if ("POST".equalsIgnoreCase(request.getMethod()) && "/login".equals(path)) {
            String ip = RequestMetadataUtil.extractIp(request);
            String email = request.getParameter("username");
            if (loginAttemptService.isBlocked("ip:" + ip)
                    || (email != null && loginAttemptService.isBlocked(email.trim().toLowerCase()))) {
                auditLogService.record(null, email != null ? email.trim().toLowerCase() : "unknown",
                        AuditAction.LOGIN_LOCKED, "USER", null, AuditResult.DENIED,
                        "Login attempt blocked by temporary rate limiter.",
                        ip, RequestMetadataUtil.extractUserAgent(request));
                response.sendRedirect("/login?error=true");
                return;
            }
        }

        // Verify authenticated user is still active in DB
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof SmartVaultUserDetails details) {
            if (!isStaticPath(path)) {
                Optional<User> optUser = userRepository.findById(details.getId());
                if (optUser.isEmpty() || !optUser.get().isActive()) {
                    SecurityContextHolder.clearContext();
                    HttpSession session = request.getSession(false);
                    if (session != null) {
                        session.invalidate();
                    }
                    if (path.startsWith("/api/")) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        response.getWriter().write("{\"error\":\"ACCOUNT_DISABLED\",\"message\":\"Your account has been deactivated.\"}");
                        return;
                    }
                    response.sendRedirect("/login?disabled=true");
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isStaticPath(String path) {
        return path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/vendor/") || path.startsWith("/images/");
    }
}
