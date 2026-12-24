package com.smartvault.security;

import com.smartvault.config.SecurityProperties;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory rate limiter for login attempts by email/IP key.
 */
@Service
public class LoginAttemptService {

    private static final class AttemptRecord {
        int count;
        Instant firstAttempt;
        Instant lockedUntil;
    }

    private final SecurityProperties properties;
    private final Map<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService(SecurityProperties properties) {
        this.properties = properties;
    }

    public boolean isBlocked(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        AttemptRecord rec = attempts.get(key.toLowerCase());
        if (rec == null) {
            return false;
        }
        synchronized (rec) {
            if (rec.lockedUntil != null && rec.lockedUntil.isAfter(Instant.now())) {
                return true;
            }
            if (rec.lockedUntil != null && rec.lockedUntil.isBefore(Instant.now())) {
                attempts.remove(key.toLowerCase());
            }
            return false;
        }
    }

    public void recordFailure(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        String normalized = key.toLowerCase();
        Instant now = Instant.now();
        AttemptRecord rec = attempts.computeIfAbsent(normalized, k -> new AttemptRecord());
        synchronized (rec) {
            if (rec.firstAttempt == null || Duration.between(rec.firstAttempt, now).toMinutes() > properties.getLoginLockoutMinutes()) {
                rec.count = 0;
                rec.firstAttempt = now;
                rec.lockedUntil = null;
            }
            rec.count++;
            if (rec.count >= properties.getLoginMaxAttempts()) {
                rec.lockedUntil = now.plus(Duration.ofMinutes(properties.getLoginLockoutMinutes()));
            }
        }
    }

    public void recordSuccess(String key) {
        if (key != null && !key.isBlank()) {
            attempts.remove(key.toLowerCase());
        }
    }
}
