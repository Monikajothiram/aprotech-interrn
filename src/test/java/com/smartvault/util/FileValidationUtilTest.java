package com.smartvault.util;

import com.smartvault.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class FileValidationUtilTest {

    @Test
    void validPdfPassesValidation() {
        byte[] pdf = "%PDF-1.7\n%test\n".getBytes(StandardCharsets.US_ASCII);
        var result = FileValidationUtil.validateAndInspect("report.pdf", "application/pdf", pdf, 1024 * 1024);
        assertEquals("pdf", result.extension());
        assertEquals("application/pdf", result.canonicalMimeType());
    }

    @Test
    void rejectsExecutableAndDoubleExtensions() {
        byte[] data = "MZtest".getBytes(StandardCharsets.US_ASCII);
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("malware.exe", "application/octet-stream", data, 1024));
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("invoice.exe.pdf", "application/pdf", "%PDF-1.4".getBytes(), 1024));
    }

    @Test
    void rejectsPathTraversalFilenames() {
        byte[] data = "hello world".getBytes(StandardCharsets.UTF_8);
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("../../etc/passwd.txt", "text/plain", data, 1024));
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("folder\\evil.txt", "text/plain", data, 1024));
    }

    @Test
    void rejectsSpoofedMagicBytes() {
        byte[] fakePdf = "not actually a pdf".getBytes(StandardCharsets.UTF_8);
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("fake.pdf", "application/pdf", fakePdf, 1024));
    }

    @Test
    void rejectsOversizedFile() {
        byte[] big = new byte[2048];
        big[0] = '%'; big[1] = 'P'; big[2] = 'D'; big[3] = 'F'; big[4] = '-';
        assertThrows(BadRequestException.class,
                () -> FileValidationUtil.validateAndInspect("big.pdf", "application/pdf", big, 1024));
    }

    @Test
    void rejectsTraversalFolderNames() {
        assertThrows(BadRequestException.class, () -> FileValidationUtil.sanitizeFolderName("../secrets"));
        assertThrows(BadRequestException.class, () -> FileValidationUtil.sanitizeFolderName("a/b"));
        assertEquals("Finance 2026", FileValidationUtil.sanitizeFolderName("  Finance 2026  "));
    }
}
