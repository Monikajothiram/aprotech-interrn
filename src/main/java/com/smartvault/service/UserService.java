package com.smartvault.service;

import com.smartvault.config.StorageProperties;
import com.smartvault.dto.ChangePasswordRequest;
import com.smartvault.dto.RegisterRequest;
import com.smartvault.dto.UpdateProfileRequest;
import com.smartvault.dto.UserDto;
import com.smartvault.dto.UserLookupDto;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.NotificationType;
import com.smartvault.entity.Role;
import com.smartvault.entity.RoleName;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.entity.UserPreference;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.ConflictException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.RoleRepository;
import com.smartvault.repository.StorageQuotaRepository;
import com.smartvault.repository.UserPreferenceRepository;
import com.smartvault.repository.UserRepository;
import com.smartvault.util.RequestMetadataUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StorageQuotaRepository storageQuotaRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final StorageProperties storageProperties;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       StorageQuotaRepository storageQuotaRepository,
                       UserPreferenceRepository preferenceRepository,
                       StorageProperties storageProperties,
                       PasswordEncoder passwordEncoder,
                       AuditLogService auditLogService,
                       NotificationService notificationService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.storageQuotaRepository = storageQuotaRepository;
        this.preferenceRepository = preferenceRepository;
        this.storageProperties = storageProperties;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    /**
     * Public self-registration. Always assigns ROLE_USER exclusively.
     */
    @Transactional
    public UserDto register(RegisterRequest req, HttpServletRequest httpRequest) {
        if (!req.getPassword().equals(req.getConfirmPassword())) {
            throw new BadRequestException("PASSWORD_MISMATCH", "Passwords do not match.");
        }
        String normalizedEmail = req.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("EMAIL_EXISTS", "An account with this email address already exists.");
        }

        Role userRole = roleRepository.findByName(RoleName.ROLE_USER)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_USER, "Standard User")));

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setFullName(RequestMetadataUtil.sanitize(req.getFullName(), 120));
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setActive(true);
        user.setRoles(Set.of(userRole));
        user = userRepository.save(user);

        StorageQuota quota = storageQuotaRepository.save(new StorageQuota(user, storageProperties.getDefaultQuotaBytes()));
        UserPreference pref = preferenceRepository.save(new UserPreference(user));

        auditLogService.record(user, AuditAction.USER_REGISTERED, "USER", user.getUserUuid(),
                AuditResult.SUCCESS, "New standard user account registered.", httpRequest);

        return DtoMapper.toUserDto(user, quota, pref);
    }

    @Transactional(readOnly = true)
    public User requireUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
    }

    @Transactional(readOnly = true)
    public UserDto getUserDto(Long userId) {
        User user = requireUserById(userId);
        StorageQuota quota = storageQuotaRepository.findByUserId(userId).orElse(null);
        UserPreference pref = preferenceRepository.findByUserId(userId).orElse(null);
        return DtoMapper.toUserDto(user, quota, pref);
    }

    @Transactional
    public UserDto updateProfile(Long userId, UpdateProfileRequest req, HttpServletRequest httpRequest) {
        User user = requireUserById(userId);
        user.setFullName(RequestMetadataUtil.sanitize(req.getFullName(), 120));
        final User savedUser = userRepository.save(user);

        UserPreference pref = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> new UserPreference(savedUser));
        pref.setTheme("dark".equalsIgnoreCase(req.getTheme()) ? "dark" : "light");
        pref.setTimezone(RequestMetadataUtil.sanitize(req.getTimezone(), 64));
        pref.setDefaultView("grid".equalsIgnoreCase(req.getDefaultView()) ? "grid" : "list");
        pref.setItemsPerPage(req.getItemsPerPage());
        pref = preferenceRepository.save(pref);

        auditLogService.record(savedUser, AuditAction.PROFILE_UPDATED, "USER", savedUser.getUserUuid(),
                AuditResult.SUCCESS, "User profile and preferences updated.", httpRequest);

        StorageQuota quota = storageQuotaRepository.findByUserId(userId).orElse(null);
        return DtoMapper.toUserDto(savedUser, quota, pref);
    }

    @Transactional
    public void updateThemePreference(Long userId, String theme) {
        User user = requireUserById(userId);
        UserPreference pref = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> new UserPreference(user));
        pref.setTheme("dark".equalsIgnoreCase(theme) ? "dark" : "light");
        preferenceRepository.save(pref);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req, HttpServletRequest httpRequest) {
        if (!req.getNewPassword().equals(req.getConfirmPassword())) {
            throw new BadRequestException("PASSWORD_MISMATCH", "New passwords do not match.");
        }
        User user = requireUserById(userId);
        if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
            auditLogService.record(user, AuditAction.PASSWORD_CHANGED, "USER", user.getUserUuid(),
                    AuditResult.FAILURE, "Password change failed due to incorrect current password.", httpRequest);
            throw new BadRequestException("INVALID_PASSWORD", "Current password is incorrect.");
        }
        if (passwordEncoder.matches(req.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("PASSWORD_REUSED", "New password must be different from your current password.");
        }

        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setPasswordChangedAt(Instant.now());
        userRepository.save(user);

        notificationService.notifyUser(user, NotificationType.PASSWORD_CHANGED,
                "Password Changed",
                "Your SmartVault account password was changed successfully. If this was not you, contact an administrator immediately.",
                "USER", user.getUserUuid());

        auditLogService.record(user, AuditAction.PASSWORD_CHANGED, "USER", user.getUserUuid(),
                AuditResult.SUCCESS, "User password changed successfully.", httpRequest);
    }

    @Transactional(readOnly = true)
    public Optional<UserLookupDto> lookupActiveUserByExactEmail(String email, Long requesterId) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        String normalized = email.trim().toLowerCase();
        return userRepository.findByEmailIgnoreCase(normalized)
                .filter(User::isActive)
                .filter(u -> !u.getId().equals(requesterId))
                .map(u -> new UserLookupDto(u.getUserUuid(), u.getFullName(), u.getEmail()));
    }
}
