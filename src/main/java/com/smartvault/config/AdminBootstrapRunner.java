package com.smartvault.config;

import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Role;
import com.smartvault.entity.RoleName;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.entity.UserPreference;
import com.smartvault.repository.RoleRepository;
import com.smartvault.repository.StorageQuotaRepository;
import com.smartvault.repository.UserPreferenceRepository;
import com.smartvault.repository.UserRepository;
import com.smartvault.service.AuditLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Bootstraps initial administrator account strictly from environment variables.
 * Never uses hardcoded passwords.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapProperties adminProperties;
    private final StorageProperties storageProperties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StorageQuotaRepository storageQuotaRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public AdminBootstrapRunner(AdminBootstrapProperties adminProperties,
                                StorageProperties storageProperties,
                                UserRepository userRepository,
                                RoleRepository roleRepository,
                                StorageQuotaRepository storageQuotaRepository,
                                UserPreferenceRepository userPreferenceRepository,
                                PasswordEncoder passwordEncoder,
                                AuditLogService auditLogService) {
        this.adminProperties = adminProperties;
        this.storageProperties = storageProperties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.storageQuotaRepository = storageQuotaRepository;
        this.userPreferenceRepository = userPreferenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = adminProperties.getEmail();
        String password = adminProperties.getPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.info("Admin bootstrap skipped: SMARTVAULT_ADMIN_EMAIL or SMARTVAULT_ADMIN_PASSWORD not set.");
            return;
        }
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }
        if (password.length() < 12) {
            log.warn("Admin bootstrap skipped: SMARTVAULT_ADMIN_PASSWORD must be at least 12 characters.");
            return;
        }

        Role adminRole = roleRepository.findByName(RoleName.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_ADMIN, "System Administrator")));
        Role userRole = roleRepository.findByName(RoleName.ROLE_USER)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_USER, "Standard User")));

        User admin = new User();
        admin.setEmail(normalizedEmail);
        admin.setFullName(adminProperties.getName() == null || adminProperties.getName().isBlank()
                ? "System Administrator" : adminProperties.getName().trim());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setActive(true);
        admin.setRoles(Set.of(adminRole, userRole));
        admin = userRepository.save(admin);

        storageQuotaRepository.save(new StorageQuota(admin, storageProperties.getDefaultQuotaBytes()));
        userPreferenceRepository.save(new UserPreference(admin));

        auditLogService.record(admin, AuditAction.ADMIN_BOOTSTRAP, "USER", admin.getUserUuid(),
                AuditResult.SUCCESS, "Initial administrator account bootstrapped from environment configuration.", null);
        log.info("Initial administrator account created for '{}'.", normalizedEmail);
    }
}
