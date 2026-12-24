package com.smartvault.service;

import com.smartvault.entity.Notification;
import com.smartvault.entity.NotificationType;
import com.smartvault.entity.User;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.repository.NotificationRepository;
import com.smartvault.util.RequestMetadataUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void notifyUser(User user,
                           NotificationType type,
                           String title,
                           String message,
                           String resourceType,
                           String resourceUuid) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(RequestMetadataUtil.sanitize(title, 150));
        notification.setMessage(RequestMetadataUtil.sanitize(message, 600));
        notification.setResourceType(resourceType);
        notification.setResourceUuid(resourceUuid);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public Page<Notification> getUserNotifications(Long userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public List<Notification> getRecentNotifications(Long userId) {
        return notificationRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public void markAsRead(String notificationUuid, Long userId) {
        Notification notification = notificationRepository.findByNotificationUuidAndUserId(notificationUuid, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return notificationRepository.markAllReadForUser(userId, Instant.now());
    }
}
