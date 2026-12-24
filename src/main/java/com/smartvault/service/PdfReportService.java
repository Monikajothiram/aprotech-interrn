package com.smartvault.service;

import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditLog;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Document;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.exception.SmartVaultException;
import com.smartvault.repository.AuditLogRepository;
import com.smartvault.repository.DocumentRepository;
import com.smartvault.repository.StorageQuotaRepository;
import com.smartvault.repository.UserRepository;
import com.smartvault.util.FormatUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates SmartVault-branded PDF reports using Apache PDFBox 3.x.
 */
@Service
public class PdfReportService {

    private static final Color NAVY = new Color(15, 23, 42);
    private static final Color ROYAL = new Color(37, 99, 235);
    private static final Color SLATE_LIGHT = new Color(241, 245, 249);
    private static final Color BORDER = new Color(203, 213, 225);
    private static final Color TEXT_DARK = new Color(30, 41, 59);
    private static final Color TEXT_MUTED = new Color(100, 116, 139);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final DocumentRepository documentRepository;
    private final StorageQuotaService quotaService;
    private final StorageQuotaRepository quotaRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public PdfReportService(DocumentRepository documentRepository,
                            StorageQuotaService quotaService,
                            StorageQuotaRepository quotaRepository,
                            AuditLogRepository auditLogRepository,
                            UserRepository userRepository,
                            AuditLogService auditLogService) {
        this.documentRepository = documentRepository;
        this.quotaService = quotaService;
        this.quotaRepository = quotaRepository;
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public byte[] generateUserDocumentInventory(User user, HttpServletRequest request) {
        List<Document> docs = documentRepository.findByOwnerIdAndDeletedFalseOrderByUpdatedAtDesc(user.getId());
        StorageQuota quota = quotaService.getOrCreateQuota(user);

        List<String[]> rows = docs.stream().map(d -> new String[]{
                truncate(d.getTitle(), 28),
                d.getCategory().name(),
                "v" + d.getCurrentVersionNumber(),
                FormatUtil.formatBytes(d.getTotalVersionsSizeBytes()),
                d.getFolder() != null ? truncate(d.getFolder().getName(), 16) : "Root",
                TS_FMT.format(d.getUpdatedAt())
        }).toList();

        byte[] pdf = buildPdfReport(
                "Document Inventory Report",
                "Prepared for: " + user.getFullName() + " (" + user.getEmail() + ")",
                List.of(
                        new String[]{"Active Documents", String.valueOf(docs.size())},
                        new String[]{"Storage Used", FormatUtil.formatBytes(quota.getUsedBytes())},
                        new String[]{"Remaining Quota", FormatUtil.formatBytes(quota.getRemainingBytes())}
                ),
                new String[]{"Title", "Category", "Ver", "Total Size", "Folder", "Updated"},
                new float[]{145, 72, 38, 72, 85, 95},
                rows
        );
        auditLogService.record(user, AuditAction.REPORT_GENERATED, "REPORT", "USER_INVENTORY",
                AuditResult.SUCCESS, "Generated personal Document Inventory PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateUserStorageReport(User user, HttpServletRequest request) {
        StorageQuota quota = quotaService.getOrCreateQuota(user);
        List<Object[]> byCategory = documentRepository.aggregateByCategoryForOwner(user.getId());

        List<String[]> rows = new ArrayList<>();
        for (Object[] row : byCategory) {
            long count = ((Number) row[1]).longValue();
            long bytes = ((Number) row[2]).longValue();
            double share = quota.getUsedBytes() > 0 ? (bytes * 100.0) / quota.getUsedBytes() : 0.0;
            rows.add(new String[]{
                    String.valueOf(row[0]),
                    String.valueOf(count),
                    FormatUtil.formatBytes(bytes),
                    String.format("%.1f%%", share)
            });
        }

        byte[] pdf = buildPdfReport(
                "Storage Usage Report",
                "Prepared for: " + user.getFullName() + " (" + user.getEmail() + ")",
                List.of(
                        new String[]{"Total Quota", FormatUtil.formatBytes(quota.getQuotaBytes())},
                        new String[]{"Used Storage", FormatUtil.formatBytes(quota.getUsedBytes())},
                        new String[]{"Utilization", String.format("%.1f%%", quota.getUsagePercentage())}
                ),
                new String[]{"Category", "Document Count", "Storage Consumed (incl. versions)", "Share of Used"},
                new float[]{140, 105, 170, 92},
                rows
        );
        auditLogService.record(user, AuditAction.REPORT_GENERATED, "REPORT", "USER_STORAGE",
                AuditResult.SUCCESS, "Generated personal Storage Usage PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateUserActivityReport(User user, HttpServletRequest request) {
        List<AuditLog> logs = auditLogRepository.findRecentForUserReport(user.getId(), PageRequest.of(0, 60));
        List<String[]> rows = logs.stream().map(a -> new String[]{
                TS_FMT.format(a.getCreatedAt()),
                a.getAction().name(),
                a.getResult().name(),
                truncate(a.getDescription(), 52)
        }).toList();

        byte[] pdf = buildPdfReport(
                "Document Activity History",
                "Prepared for: " + user.getFullName() + " (" + user.getEmail() + ")",
                List.of(
                        new String[]{"Events Included", String.valueOf(logs.size())},
                        new String[]{"Account", truncate(user.getEmail(), 24)},
                        new String[]{"Scope", "Last 60 Events"}
                ),
                new String[]{"Timestamp", "Action", "Result", "Description"},
                new float[]{100, 125, 58, 224},
                rows
        );
        auditLogService.record(user, AuditAction.REPORT_GENERATED, "REPORT", "USER_ACTIVITY",
                AuditResult.SUCCESS, "Generated personal Activity History PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateAdminUserStatsReport(User admin, HttpServletRequest request) {
        List<User> users = userRepository.findAll();
        long active = users.stream().filter(User::isActive).count();
        List<String[]> rows = users.stream().map(u -> {
            StorageQuota q = quotaRepository.findByUserId(u.getId()).orElse(null);
            return new String[]{
                    truncate(u.getFullName(), 22),
                    truncate(u.getEmail(), 30),
                    u.isActive() ? "Active" : "Disabled",
                    q != null ? FormatUtil.formatBytes(q.getUsedBytes()) : "0 B",
                    q != null ? FormatUtil.formatBytes(q.getQuotaBytes()) : "0 B",
                    TS_FMT.format(u.getCreatedAt())
            };
        }).toList();

        byte[] pdf = buildPdfReport(
                "Administrator User Statistics Report",
                "Generated by: " + admin.getFullName() + " (ROLE_ADMIN)",
                List.of(
                        new String[]{"Total Users", String.valueOf(users.size())},
                        new String[]{"Active Accounts", String.valueOf(active)},
                        new String[]{"Disabled Accounts", String.valueOf(users.size() - active)}
                ),
                new String[]{"Name", "Email", "Status", "Used", "Quota", "Registered"},
                new float[]{95, 130, 52, 68, 68, 94},
                rows
        );
        auditLogService.record(admin, AuditAction.REPORT_GENERATED, "REPORT", "ADMIN_USERS",
                AuditResult.SUCCESS, "Generated Administrator User Statistics PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateAdminStorageReport(User admin, HttpServletRequest request) {
        List<StorageQuota> quotas = quotaRepository.findTopUsersByStorage();
        long totalUsed = quotaRepository.sumTotalUsedBytes();
        long totalQuota = quotaRepository.sumTotalQuotaBytes();

        List<String[]> rows = quotas.stream().map(q -> new String[]{
                truncate(q.getUser().getFullName(), 24),
                truncate(q.getUser().getEmail(), 30),
                FormatUtil.formatBytes(q.getUsedBytes()),
                FormatUtil.formatBytes(q.getQuotaBytes()),
                String.format("%.1f%%", q.getUsagePercentage())
        }).toList();

        byte[] pdf = buildPdfReport(
                "System Storage Utilization Report",
                "Generated by: " + admin.getFullName() + " (ROLE_ADMIN)",
                List.of(
                        new String[]{"Total Used", FormatUtil.formatBytes(totalUsed)},
                        new String[]{"Total Assigned Quota", FormatUtil.formatBytes(totalQuota)},
                        new String[]{"Active Documents", String.valueOf(documentRepository.countByDeletedFalse())}
                ),
                new String[]{"User Name", "Email", "Used Storage", "Assigned Quota", "Utilization"},
                new float[]{115, 145, 85, 92, 70},
                rows
        );
        auditLogService.record(admin, AuditAction.REPORT_GENERATED, "REPORT", "ADMIN_STORAGE",
                AuditResult.SUCCESS, "Generated Administrator Storage Utilization PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateAdminSecurityReport(User admin, HttpServletRequest request) {
        Instant sevenDaysAgo = Instant.now().minus(7, ChronoUnit.DAYS);
        long failedLogins = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.LOGIN_FAILURE, sevenDaysAgo);
        long unauthorized = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.UNAUTHORIZED_ACCESS, sevenDaysAgo);
        long integrityFails = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.INTEGRITY_FAILURE, sevenDaysAgo);

        List<AuditAction> securityActions = List.of(
                AuditAction.LOGIN_FAILURE, AuditAction.LOGIN_LOCKED,
                AuditAction.UNAUTHORIZED_ACCESS, AuditAction.INTEGRITY_FAILURE,
                AuditAction.QUOTA_EXCEEDED, AuditAction.ADMIN_USER_STATUS_CHANGED,
                AuditAction.ADMIN_QUOTA_UPDATED
        );
        List<AuditLog> events = auditLogRepository.findRecentSecurityEvents(securityActions, PageRequest.of(0, 60));
        List<String[]> rows = events.stream().map(a -> new String[]{
                TS_FMT.format(a.getCreatedAt()),
                a.getUserEmail() != null ? truncate(a.getUserEmail(), 24) : "anonymous",
                a.getAction().name(),
                a.getResult().name(),
                truncate(a.getDescription(), 36)
        }).toList();

        byte[] pdf = buildPdfReport(
                "Security Activity Report (Last 7 Days)",
                "Generated by: " + admin.getFullName() + " (ROLE_ADMIN)",
                List.of(
                        new String[]{"Failed Logins (7d)", String.valueOf(failedLogins)},
                        new String[]{"Unauthorized Attempts (7d)", String.valueOf(unauthorized)},
                        new String[]{"Integrity Failures (7d)", String.valueOf(integrityFails)}
                ),
                new String[]{"Timestamp", "Account", "Event", "Result", "Summary"},
                new float[]{92, 105, 110, 52, 148},
                rows
        );
        auditLogService.record(admin, AuditAction.REPORT_GENERATED, "REPORT", "ADMIN_SECURITY",
                AuditResult.SUCCESS, "Generated Administrator Security Activity PDF report.", request);
        return pdf;
    }

    @Transactional(readOnly = true)
    public byte[] generateAdminAuditSummaryReport(User admin, HttpServletRequest request) {
        List<AuditLog> events = auditLogRepository.findRecentForAdminReport(PageRequest.of(0, 80));
        long totalSuccess = events.stream().filter(e -> e.getResult() == AuditResult.SUCCESS).count();
        long totalDeniedOrFail = events.size() - totalSuccess;

        List<String[]> rows = events.stream().map(a -> new String[]{
                TS_FMT.format(a.getCreatedAt()),
                a.getUserEmail() != null ? truncate(a.getUserEmail(), 22) : "system",
                a.getAction().name(),
                a.getResult().name(),
                truncate(a.getDescription(), 38)
        }).toList();

        byte[] pdf = buildPdfReport(
                "System Audit Summary Report",
                "Generated by: " + admin.getFullName() + " (ROLE_ADMIN)",
                List.of(
                        new String[]{"Events Listed", String.valueOf(events.size())},
                        new String[]{"Successful", String.valueOf(totalSuccess)},
                        new String[]{"Denied / Failed", String.valueOf(totalDeniedOrFail)}
                ),
                new String[]{"Timestamp", "User", "Action", "Result", "Details"},
                new float[]{92, 95, 112, 52, 156},
                rows
        );
        auditLogService.record(admin, AuditAction.REPORT_GENERATED, "REPORT", "ADMIN_AUDIT",
                AuditResult.SUCCESS, "Generated Administrator System Audit Summary PDF report.", request);
        return pdf;
    }

    private byte[] buildPdfReport(String title,
                                  String subtitle,
                                  List<String[]> kpis,
                                  String[] headers,
                                  float[] colWidths,
                                  List<String[]> rows) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            float pageWidth = PDRectangle.LETTER.getWidth();
            float pageHeight = PDRectangle.LETTER.getHeight();
            float margin = 48f;
            float contentWidth = pageWidth - (2 * margin);
            float rowHeight = 18f;
            String generatedStr = TS_FMT.format(Instant.now());

            PDPage page = new PDPage(PDRectangle.LETTER);
            document.addPage(page);
            PDPageContentStream cs = new PDPageContentStream(document, page);

            float y = drawHeader(cs, fontBold, fontRegular, pageWidth, pageHeight, margin, title, subtitle, generatedStr);
            y = drawKpiStrip(cs, fontBold, fontRegular, margin, contentWidth, y, kpis);
            y = drawTableHeader(cs, fontBold, margin, contentWidth, y, headers, colWidths);

            int rowIndex = 0;
            if (rows.isEmpty()) {
                cs.setNonStrokingColor(TEXT_MUTED);
                cs.beginText();
                cs.setFont(fontRegular, 9);
                cs.newLineAtOffset(margin + 6, y - 14);
                cs.showText("No records available for the selected report period.");
                cs.endText();
            } else {
                for (String[] row : rows) {
                    if (y < margin + 45) {
                        cs.close();
                        page = new PDPage(PDRectangle.LETTER);
                        document.addPage(page);
                        cs = new PDPageContentStream(document, page);
                        y = pageHeight - margin;
                        drawMiniHeader(cs, fontBold, fontRegular, margin, pageWidth, y, title);
                        y -= 28;
                        y = drawTableHeader(cs, fontBold, margin, contentWidth, y, headers, colWidths);
                    }
                    if (rowIndex % 2 == 1) {
                        cs.setNonStrokingColor(SLATE_LIGHT);
                        cs.addRect(margin, y - rowHeight, contentWidth, rowHeight);
                        cs.fill();
                    }
                    cs.setStrokingColor(BORDER);
                    cs.setLineWidth(0.4f);
                    cs.moveTo(margin, y - rowHeight);
                    cs.lineTo(margin + contentWidth, y - rowHeight);
                    cs.stroke();

                    float x = margin + 4;
                    cs.setNonStrokingColor(TEXT_DARK);
                    for (int c = 0; c < headers.length; c++) {
                        String val = c < row.length ? sanitizePdfText(row[c]) : "";
                        cs.beginText();
                        cs.setFont(fontRegular, 7.5f);
                        cs.newLineAtOffset(x, y - 12);
                        cs.showText(fitText(val, fontRegular, 7.5f, colWidths[c] - 8));
                        cs.endText();
                        x += colWidths[c];
                    }
                    y -= rowHeight;
                    rowIndex++;
                }
            }
            cs.close();

            // Stamp footer & "Page X of Y" on every page
            int totalPages = document.getNumberOfPages();
            for (int i = 0; i < totalPages; i++) {
                PDPage p = document.getPage(i);
                try (PDPageContentStream fcs = new PDPageContentStream(document, p, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    fcs.setStrokingColor(BORDER);
                    fcs.setLineWidth(0.5f);
                    fcs.moveTo(margin, margin - 6);
                    fcs.lineTo(pageWidth - margin, margin - 6);
                    fcs.stroke();

                    fcs.setNonStrokingColor(TEXT_MUTED);
                    fcs.beginText();
                    fcs.setFont(fontRegular, 8);
                    fcs.newLineAtOffset(margin, margin - 20);
                    fcs.showText("SmartVault - Secure Document Management & Access Control Platform  |  Confidential");
                    fcs.endText();

                    String pageText = "Page " + (i + 1) + " of " + totalPages;
                    float textWidth = fontRegular.getStringWidth(pageText) / 1000 * 8;
                    fcs.beginText();
                    fcs.setFont(fontRegular, 8);
                    fcs.newLineAtOffset(pageWidth - margin - textWidth, margin - 20);
                    fcs.showText(pageText);
                    fcs.endText();
                }
            }

            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new SmartVaultException(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_GENERATION_ERROR",
                    "Failed to generate PDF report.", ex);
        }
    }

    private float drawHeader(PDPageContentStream cs,
                             PDType1Font bold,
                             PDType1Font regular,
                             float pageWidth,
                             float pageHeight,
                             float margin,
                             String title,
                             String subtitle,
                             String generatedStr) throws IOException {
        float bannerHeight = 68f;
        cs.setNonStrokingColor(NAVY);
        cs.addRect(0, pageHeight - bannerHeight, pageWidth, bannerHeight);
        cs.fill();

        cs.setNonStrokingColor(ROYAL);
        cs.addRect(0, pageHeight - bannerHeight, pageWidth, 4f);
        cs.fill();

        cs.setNonStrokingColor(Color.WHITE);
        cs.beginText();
        cs.setFont(bold, 18);
        cs.newLineAtOffset(margin, pageHeight - 36);
        cs.showText("SmartVault");
        cs.endText();

        cs.setNonStrokingColor(new Color(203, 213, 225));
        cs.beginText();
        cs.setFont(regular, 9);
        cs.newLineAtOffset(margin, pageHeight - 52);
        cs.showText("Secure Document Management & Access Control Platform");
        cs.endText();

        String rightLabel = "Generated: " + generatedStr;
        float rw = regular.getStringWidth(rightLabel) / 1000 * 8.5f;
        cs.beginText();
        cs.setFont(regular, 8.5f);
        cs.newLineAtOffset(pageWidth - margin - rw, pageHeight - 40);
        cs.showText(rightLabel);
        cs.endText();

        float y = pageHeight - bannerHeight - 30;
        cs.setNonStrokingColor(NAVY);
        cs.beginText();
        cs.setFont(bold, 15);
        cs.newLineAtOffset(margin, y);
        cs.showText(sanitizePdfText(title));
        cs.endText();

        y -= 16;
        cs.setNonStrokingColor(TEXT_MUTED);
        cs.beginText();
        cs.setFont(regular, 9.5f);
        cs.newLineAtOffset(margin, y);
        cs.showText(sanitizePdfText(subtitle));
        cs.endText();

        return y - 20;
    }

    private void drawMiniHeader(PDPageContentStream cs,
                                PDType1Font bold,
                                PDType1Font regular,
                                float margin,
                                float pageWidth,
                                float y,
                                String title) throws IOException {
        cs.setNonStrokingColor(NAVY);
        cs.beginText();
        cs.setFont(bold, 10);
        cs.newLineAtOffset(margin, y);
        cs.showText("SmartVault  -  " + sanitizePdfText(title) + " (continued)");
        cs.endText();

        cs.setStrokingColor(ROYAL);
        cs.setLineWidth(1f);
        cs.moveTo(margin, y - 6);
        cs.lineTo(pageWidth - margin, y - 6);
        cs.stroke();
    }

    private float drawKpiStrip(PDPageContentStream cs,
                               PDType1Font bold,
                               PDType1Font regular,
                               float margin,
                               float contentWidth,
                               float y,
                               List<String[]> kpis) throws IOException {
        int count = kpis.size();
        if (count == 0) {
            return y;
        }
        float gap = 12f;
        float boxWidth = (contentWidth - gap * (count - 1)) / count;
        float boxHeight = 46f;

        for (int i = 0; i < count; i++) {
            float bx = margin + i * (boxWidth + gap);
            cs.setNonStrokingColor(SLATE_LIGHT);
            cs.addRect(bx, y - boxHeight, boxWidth, boxHeight);
            cs.fill();

            cs.setStrokingColor(BORDER);
            cs.setLineWidth(0.6f);
            cs.addRect(bx, y - boxHeight, boxWidth, boxHeight);
            cs.stroke();

            cs.setNonStrokingColor(ROYAL);
            cs.addRect(bx, y - boxHeight, 3f, boxHeight);
            cs.fill();

            cs.setNonStrokingColor(TEXT_MUTED);
            cs.beginText();
            cs.setFont(regular, 8);
            cs.newLineAtOffset(bx + 12, y - 16);
            cs.showText(sanitizePdfText(kpis.get(i)[0]));
            cs.endText();

            cs.setNonStrokingColor(NAVY);
            cs.beginText();
            cs.setFont(bold, 13);
            cs.newLineAtOffset(bx + 12, y - 35);
            cs.showText(sanitizePdfText(kpis.get(i)[1]));
            cs.endText();
        }
        return y - boxHeight - 20;
    }

    private float drawTableHeader(PDPageContentStream cs,
                                  PDType1Font bold,
                                  float margin,
                                  float contentWidth,
                                  float y,
                                  String[] headers,
                                  float[] colWidths) throws IOException {
        float h = 22f;
        cs.setNonStrokingColor(NAVY);
        cs.addRect(margin, y - h, contentWidth, h);
        cs.fill();

        float x = margin + 4;
        cs.setNonStrokingColor(Color.WHITE);
        for (int i = 0; i < headers.length; i++) {
            cs.beginText();
            cs.setFont(bold, 8.2f);
            cs.newLineAtOffset(x, y - 14);
            cs.showText(sanitizePdfText(headers[i]));
            cs.endText();
            x += colWidths[i];
        }
        return y - h;
    }

    private String sanitizePdfText(String input) {
        if (input == null) {
            return "";
        }
        // Standard 14 Helvetica supports WinAnsi characters only; strip unsupported control/unicode glyphs
        StringBuilder sb = new StringBuilder(input.length());
        for (char c : input.toCharArray()) {
            if (c >= 32 && c <= 126) {
                sb.append(c);
            } else if (c >= 160 && c <= 255) {
                sb.append(c);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private String fitText(String text, PDType1Font font, float fontSize, float maxWidth) throws IOException {
        if (text == null || text.isEmpty()) {
            return "";
        }
        float w = font.getStringWidth(text) / 1000 * fontSize;
        if (w <= maxWidth) {
            return text;
        }
        String candidate = text;
        while (candidate.length() > 3 && (font.getStringWidth(candidate + "...") / 1000 * fontSize) > maxWidth) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        return candidate + "...";
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() > max ? s.substring(0, max - 3) + "..." : s;
    }
}
