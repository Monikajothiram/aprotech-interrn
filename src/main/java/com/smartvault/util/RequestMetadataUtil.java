package com.smartvault.util;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestMetadataUtil {

    private RequestMetadataUtil() {
    }

    public static String extractIp(HttpServletRequest request) {
        if (request == null) {
            return "system";
        }
        String ip = request.getRemoteAddr();
        if (ip == null || ip.isBlank()) {
            return "unknown";
        }
        return sanitize(ip, 64);
    }

    public static String extractUserAgent(HttpServletRequest request) {
        if (request == null) {
            return "system";
        }
        String ua = request.getHeader("User-Agent");
        if (ua == null || ua.isBlank()) {
            return "unknown";
        }
        return sanitize(ua, 255);
    }

    public static String sanitize(String input, int maxLength) {
        if (input == null) {
            return "";
        }
        String cleaned = input.replaceAll("[\\r\\n\\t\\p{Cntrl}]", " ").trim();
        return cleaned.length() > maxLength ? cleaned.substring(0, maxLength) : cleaned;
    }

    public static String sanitizeHeaderFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document";
        }
        String cleaned = filename.replaceAll("[^a-zA-Z0-9._\\- ()]", "_");
        return cleaned.length() > 180 ? cleaned.substring(0, 180) : cleaned;
    }
}
