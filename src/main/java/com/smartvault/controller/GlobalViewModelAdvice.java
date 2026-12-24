package com.smartvault.controller;

import com.smartvault.config.StorageProperties;
import com.smartvault.dto.UserDto;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.NotificationService;
import com.smartvault.service.UserService;
import com.smartvault.util.FormatUtil;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(annotations = Controller.class)
public class GlobalViewModelAdvice {

    private final UserService userService;
    private final NotificationService notificationService;
    private final StorageProperties storageProperties;

    public GlobalViewModelAdvice(UserService userService,
                                 NotificationService notificationService,
                                 StorageProperties storageProperties) {
        this.userService = userService;
        this.notificationService = notificationService;
        this.storageProperties = storageProperties;
    }

    @ModelAttribute
    public void populateCommonAttributes(Model model) {
        model.addAttribute("maxFileSizeFormatted", FormatUtil.formatBytes(storageProperties.getMaxFileSizeBytes()));
        model.addAttribute("maxFileSizeBytes", storageProperties.getMaxFileSizeBytes());

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof SmartVaultUserDetails details) {
            try {
                UserDto userDto = userService.getUserDto(details.getId());
                model.addAttribute("currentUser", userDto);
                model.addAttribute("isAdmin", details.isAdmin());
                model.addAttribute("appTheme", userDto.theme() != null ? userDto.theme() : "light");
                model.addAttribute("unreadCount", notificationService.getUnreadCount(details.getId()));
            } catch (Exception ignored) {
                model.addAttribute("appTheme", "light");
                model.addAttribute("unreadCount", 0L);
            }
        } else {
            model.addAttribute("appTheme", "light");
            model.addAttribute("unreadCount", 0L);
        }
    }
}
