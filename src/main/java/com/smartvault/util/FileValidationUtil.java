package com.smartvault.util;

import com.smartvault.exception.BadRequestException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Validates uploaded filenames, extensions, MIME types, and magic-byte signatures.
 */
public final class FileValidationUtil {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "xlsx", "pptx", "txt", "csv", "png", "jpg", "jpeg"
    );

    private static final Set<String> FORBIDDEN_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "ps1", "psm1", "vbs", "js", "jse", "wsf",
            "jar", "class", "dll", "msi", "scr", "com", "pif", "php", "jsp", "jspx",
            "asp", "aspx", "py", "rb", "pl", "cgi", "html", "htm", "svg", "xml", "hta"
    );

    private static final Map<String, Set<String>> ALLOWED_MIME_TYPES = Map.of(
            "pdf", Set.of("application/pdf"),
            "docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/zip", "application/octet-stream"),
            "xlsx", Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/zip", "application/octet-stream"),
            "pptx", Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/zip", "application/octet-stream"),
            "txt", Set.of("text/plain", "application/octet-stream"),
            "csv", Set.of("text/csv", "text/plain", "application/csv", "application/vnd.ms-excel", "application/octet-stream"),
            "png", Set.of("image/png"),
            "jpg", Set.of("image/jpeg", "image/pjpeg"),
            "jpeg", Set.of("image/jpeg", "image/pjpeg")
    );

    private static final Map<String, String> CANONICAL_MIME = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "txt", "text/plain",
            "csv", "text/csv",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg"
    );

    private static final int MAX_ZIP_ENTRIES = 2000;

    private FileValidationUtil() {
    }

    public record ValidatedFile(String safeFilename, String extension, String canonicalMimeType) {
    }

    public static ValidatedFile validateAndInspect(String rawFilename,
                                                   String declaredMimeType,
                                                   byte[] content,
                                                   long maxSizeBytes) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new BadRequestException("INVALID_FILENAME", "Filename must not be empty.");
        }
        if (rawFilename.contains("\0") || rawFilename.contains("..") || rawFilename.contains("/") || rawFilename.contains("\\")) {
            throw new BadRequestException("INVALID_FILENAME", "Unsafe characters or path traversal detected in filename.");
        }

        String sanitized = rawFilename
                .replaceAll("[\\p{Cntrl}]", "")
                .replaceAll("[<>:\"|?*]", "_")
                .trim();

        while (sanitized.startsWith(".")) {
            sanitized = sanitized.substring(1).trim();
        }
        if (sanitized.isEmpty() || sanitized.length() > 200) {
            throw new BadRequestException("INVALID_FILENAME", "Filename is empty or exceeds maximum allowed length (200 characters).");
        }

        int lastDot = sanitized.lastIndexOf('.');
        if (lastDot <= 0 || lastDot == sanitized.length() - 1) {
            throw new BadRequestException("UNSUPPORTED_FILE_TYPE", "File must have a valid supported extension.");
        }

        String ext = sanitized.substring(lastDot + 1).toLowerCase(Locale.ROOT);
        if (FORBIDDEN_EXTENSIONS.contains(ext) || !ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("UNSUPPORTED_FILE_TYPE",
                    "File type '." + ext + "' is not permitted. Allowed types: PDF, DOCX, XLSX, PPTX, TXT, CSV, PNG, JPG, JPEG.");
        }

        // Check for suspicious double extensions like invoice.exe.pdf
        String baseName = sanitized.substring(0, lastDot);
        int innerDot = baseName.lastIndexOf('.');
        if (innerDot > 0) {
            String innerExt = baseName.substring(innerDot + 1).toLowerCase(Locale.ROOT);
            if (FORBIDDEN_EXTENSIONS.contains(innerExt)) {
                throw new BadRequestException("UNSUPPORTED_FILE_TYPE", "Suspicious double file extension rejected.");
            }
        }

        if (content == null || content.length == 0) {
            throw new BadRequestException("EMPTY_FILE", "Uploaded file must not be empty.");
        }
        if (content.length > maxSizeBytes) {
            throw new BadRequestException("FILE_TOO_LARGE",
                    "File exceeds the maximum allowed upload size of " + FormatUtil.formatBytes(maxSizeBytes) + ".");
        }

        if (declaredMimeType != null && !declaredMimeType.isBlank()) {
            String normalizedMime = declaredMimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
            Set<String> allowedMimes = ALLOWED_MIME_TYPES.get(ext);
            if (!allowedMimes.contains(normalizedMime)) {
                throw new BadRequestException("MIME_MISMATCH",
                        "Declared MIME type '" + normalizedMime + "' does not match file extension '." + ext + "'.");
            }
        }

        validateSignature(ext, content);

        return new ValidatedFile(sanitized, ext, CANONICAL_MIME.get(ext));
    }

    private static void validateSignature(String ext, byte[] content) {
        switch (ext) {
            case "pdf" -> {
                if (!startsWith(content, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D})) { // %PDF-
                    throw new BadRequestException("INVALID_FILE_SIGNATURE", "File content does not match a valid PDF signature.");
                }
            }
            case "png" -> {
                byte[] pngSig = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
                if (!startsWith(content, pngSig)) {
                    throw new BadRequestException("INVALID_FILE_SIGNATURE", "File content does not match a valid PNG signature.");
                }
            }
            case "jpg", "jpeg" -> {
                byte[] jpgSig = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
                if (!startsWith(content, jpgSig)) {
                    throw new BadRequestException("INVALID_FILE_SIGNATURE", "File content does not match a valid JPEG signature.");
                }
            }
            case "docx", "xlsx", "pptx" -> validateOoxml(ext, content);
            case "txt", "csv" -> validatePlainText(content);
            default -> throw new BadRequestException("UNSUPPORTED_FILE_TYPE", "Unsupported file extension.");
        }
    }

    private static void validateOoxml(String ext, byte[] content) {
        byte[] zipSig = new byte[]{0x50, 0x4B, 0x03, 0x04};
        if (!startsWith(content, zipSig)) {
            throw new BadRequestException("INVALID_FILE_SIGNATURE",
                    "File content does not match a valid Office Open XML (ZIP) container signature.");
        }
        String expectedPrefix = switch (ext) {
            case "docx" -> "word/";
            case "xlsx" -> "xl/";
            case "pptx" -> "ppt/";
            default -> "";
        };
        boolean hasContentTypes = false;
        boolean hasExpectedPart = false;
        int entryCount = 0;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new BadRequestException("UNSAFE_ARCHIVE", "Office document contains too many archive entries.");
                }
                String name = entry.getName();
                if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw new BadRequestException("UNSAFE_ARCHIVE", "Archive entry contains unsafe path traversal characters.");
                }
                if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                }
                if (name.startsWith(expectedPrefix)) {
                    hasExpectedPart = true;
                }
                zis.closeEntry();
            }
        } catch (IOException ex) {
            throw new BadRequestException("INVALID_FILE_SIGNATURE", "Unable to parse Office document structure.");
        }

        if (!hasContentTypes || !hasExpectedPart) {
            throw new BadRequestException("INVALID_FILE_SIGNATURE",
                    "File content does not appear to be a valid '." + ext + "' document.");
        }
    }

    private static void validatePlainText(byte[] content) {
        // Block known binary/executable magic headers masquerading as text/csv
        if (startsWith(content, new byte[]{0x4D, 0x5A}) // MZ (Windows PE)
                || startsWith(content, new byte[]{0x7F, 0x45, 0x4C, 0x46}) // ELF
                || startsWith(content, new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE}) // Mach-O / Java class
                || startsWith(content, new byte[]{0x23, 0x21})) { // #! shell script
            throw new BadRequestException("UNSUPPORTED_FILE_TYPE", "Executable or script signature detected in text file.");
        }
        int checkLen = Math.min(content.length, 4096);
        for (int i = 0; i < checkLen; i++) {
            if (content[i] == 0x00) {
                throw new BadRequestException("INVALID_FILE_SIGNATURE", "Binary content detected inside a plain text/CSV file.");
            }
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        return Arrays.equals(Arrays.copyOfRange(data, 0, prefix.length), prefix);
    }

    public static String sanitizeFolderName(String name) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("INVALID_FOLDER_NAME", "Folder name must not be empty.");
        }
        if (name.contains("\0") || name.contains("..") || name.contains("/") || name.contains("\\")) {
            throw new BadRequestException("INVALID_FOLDER_NAME", "Folder name contains forbidden path characters.");
        }
        String sanitized = name.replaceAll("[\\p{Cntrl}]", "").replaceAll("[<>:\"|?*]", "_").trim();
        if (sanitized.isEmpty() || sanitized.length() > 150) {
            throw new BadRequestException("INVALID_FOLDER_NAME", "Folder name must be between 1 and 150 characters.");
        }
        return sanitized;
    }

    public static boolean isPreviewSupported(String extension) {
        if (extension == null) {
            return false;
        }
        return Set.of("pdf", "png", "jpg", "jpeg", "txt", "csv").contains(extension.toLowerCase(Locale.ROOT));
    }
}
