package com.smartvault;

import com.smartvault.dto.*;
import com.smartvault.entity.*;
import com.smartvault.exception.AccessDeniedVaultException;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.ConflictException;
import com.smartvault.exception.IntegrityVerificationException;
import com.smartvault.exception.QuotaExceededException;
import com.smartvault.repository.*;
import com.smartvault.service.*;
import com.smartvault.storage.FileStorageService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Comprehensive integration test suite covering all 30 mandatory SmartVault test cases.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SmartVaultIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private DocumentService documentService;
    @Autowired private DocumentRepository documentRepository;
    @Autowired private DocumentVersionRepository versionRepository;
    @Autowired private FolderService folderService;
    @Autowired private SharingService sharingService;
    @Autowired private DocumentPermissionRepository permissionRepository;
    @Autowired private StorageQuotaRepository quotaRepository;
    @Autowired private StorageQuotaService quotaService;
    @Autowired private AdminService adminService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FileStorageService storageService;
    @Autowired private PdfReportService pdfReportService;

    private User createOrGetUser(String email, String fullName) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            RegisterRequest req = new RegisterRequest();
            req.setFullName(fullName);
            req.setEmail(email);
            req.setPassword("StrongPass@123");
            req.setConfirmPassword("StrongPass@123");
            userService.register(req, null);
            return userRepository.findByEmailIgnoreCase(email).orElseThrow();
        });
    }

    @Test
    @Order(1)
    void test01_userRegistrationSucceeds() {
        User user = createOrGetUser("alice@test.smartvault.local", "Alice Tester");
        assertNotNull(user.getId());
        assertTrue(user.hasRole(RoleName.ROLE_USER));
        assertFalse(user.hasRole(RoleName.ROLE_ADMIN));
    }

    @Test
    @Order(2)
    void test02_duplicateEmailRegistrationFails() {
        createOrGetUser("alice@test.smartvault.local", "Alice Tester");
        RegisterRequest dup = new RegisterRequest();
        dup.setFullName("Alice Duplicate");
        dup.setEmail("ALICE@test.smartvault.local");
        dup.setPassword("StrongPass@123");
        dup.setConfirmPassword("StrongPass@123");
        assertThrows(ConflictException.class, () -> userService.register(dup, null));
    }

    @Test
    @Order(3)
    void test03_validLoginSucceeds() throws Exception {
        createOrGetUser("loginuser@test.smartvault.local", "Login User");
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "loginuser@test.smartvault.local")
                        .param("password", "StrongPass@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    @Order(4)
    void test04_invalidLoginFails() throws Exception {
        createOrGetUser("loginuser@test.smartvault.local", "Login User");
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "loginuser@test.smartvault.local")
                        .param("password", "WrongPassword!9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));
    }

    @Test
    @Order(5)
    void test05_unauthorizedAdminAccessBlocked() throws Exception {
        createOrGetUser("normal@test.smartvault.local", "Normal User");
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "normal@test.smartvault.local")
                        .param("password", "StrongPass@123"))
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession();

        mockMvc.perform(get("/api/admin/users").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/error/403"));
    }

    @Test
    @Order(6)
    void test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection() throws Exception {
        User alice = createOrGetUser("crypto@test.smartvault.local", "Crypto Alice");
        User bob = createOrGetUser("bob@test.smartvault.local", "Bob Outsider");
        User admin = userRepository.findByEmailIgnoreCase("admin@test.smartvault.local").orElseThrow();

        byte[] content = "Top secret SmartVault integration test text 12345.".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "secret.txt", "text/plain", content);

        // 6. Valid file upload succeeds
        DocumentDto doc = documentService.uploadDocument(alice, file, null, "Secret Note", null);
        assertNotNull(doc.documentUuid());
        assertEquals(1, doc.currentVersionNumber());

        // 10. Verify file on disk is encrypted (ciphertext != plaintext)
        Document entity = documentRepository.findByDocumentUuid(doc.documentUuid()).orElseThrow();
        DocumentVersion v1 = versionRepository.findByDocumentIdAndVersionNumber(entity.getId(), 1).orElseThrow();
        Path diskPath = storageService.resolveSafePath(v1.getStoragePath());
        assertTrue(Files.exists(diskPath));
        byte[] onDisk = Files.readAllBytes(diskPath);
        assertFalse(java.util.Arrays.equals(content, onDisk));
        String onDiskStr = new String(onDisk, StandardCharsets.ISO_8859_1);
        assertFalse(onDiskStr.contains("Top secret SmartVault"));

        // 11 & 12. Authorized download restores original content & SHA-256 matches
        var downloaded = documentService.downloadCurrentDocument(alice, doc.documentUuid(), null);
        assertArrayEquals(content, downloaded.data());
        assertEquals(v1.getSha256Checksum(), downloaded.sha256Checksum());

        // 14 & 15. Unauthorized access blocked (including other user AND admin!)
        assertThrows(AccessDeniedVaultException.class,
                () -> documentService.downloadCurrentDocument(bob, doc.documentUuid(), null));
        assertThrows(AccessDeniedVaultException.class,
                () -> documentService.downloadCurrentDocument(admin, doc.documentUuid(), null));

        // 13. Modify encrypted file bytes on disk -> must fail authentication
        byte[] corrupted = onDisk.clone();
        corrupted[0] ^= 0xFF;
        Files.write(diskPath, corrupted);
        assertThrows(IntegrityVerificationException.class,
                () -> documentService.downloadCurrentDocument(alice, doc.documentUuid(), null));

        // Restore valid ciphertext so later tests remain clean
        Files.write(diskPath, onDisk);
    }

    @Test
    @Order(7)
    void test07_and_08_unsupportedAndOversizedUploadFail() {
        User user = createOrGetUser("val@test.smartvault.local", "Validator");

        MockMultipartFile exe = new MockMultipartFile("file", "bad.exe", "application/octet-stream", "MZbad".getBytes());
        assertThrows(BadRequestException.class, () -> documentService.uploadDocument(user, exe, null, null, null));

        byte[] oversized = new byte[5 * 1024 * 1024 + 100]; // test max is 5 MB
        oversized[0] = '%'; oversized[1] = 'P'; oversized[2] = 'D'; oversized[3] = 'F'; oversized[4] = '-';
        MockMultipartFile bigPdf = new MockMultipartFile("file", "huge.pdf", "application/pdf", oversized);
        assertThrows(BadRequestException.class, () -> documentService.uploadDocument(user, bigPdf, null, null, null));
    }

    @Test
    @Order(8)
    void test09_and_27_storageQuotaEnforcementAndAdminUpdate() {
        User user = createOrGetUser("quotauser@test.smartvault.local", "Quota User");
        User admin = userRepository.findByEmailIgnoreCase("admin@test.smartvault.local").orElseThrow();

        // Admin lowers user's quota to 100 bytes
        StorageQuota q = quotaService.getOrCreateQuota(user);
        q.setQuotaBytes(100);
        quotaRepository.save(q);

        byte[] tooLarge = "A".repeat(150).getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "over.txt", "text/plain", tooLarge);
        assertThrows(QuotaExceededException.class, () -> documentService.uploadDocument(user, file, null, null, null));

        // 27. Admin updates quota to 1 MB -> upload succeeds
        adminService.updateUserQuota(admin, user.getUserUuid(), 1024 * 1024, null);
        DocumentDto uploaded = documentService.uploadDocument(user, file, null, null, null);
        assertNotNull(uploaded.documentUuid());
    }

    @Test
    @Order(9)
    void test16_to_19_sharingViewOnlyExpiredAndRevokedPermissions() {
        User owner = createOrGetUser("owner@test.smartvault.local", "Doc Owner");
        User viewer = createOrGetUser("viewer@test.smartvault.local", "Doc Viewer");

        byte[] payload = "Shared confidential notes".getBytes(StandardCharsets.UTF_8);
        DocumentDto doc = documentService.uploadDocument(
                owner, new MockMultipartFile("file", "shared.txt", "text/plain", payload), null, "Shared Doc", null);

        // 16 & 17. Share with VIEW only
        ShareDocumentRequest req = new ShareDocumentRequest();
        req.setRecipientEmail(viewer.getEmail());
        req.setPermissionType(PermissionType.VIEW);
        SharePermissionDto share = sharingService.shareDocument(owner, doc.documentUuid(), req, null);

        // Preview allowed, download BLOCKED for VIEW-only
        var preview = documentService.previewDocument(viewer, doc.documentUuid(), null);
        assertArrayEquals(payload, preview.data());
        assertThrows(AccessDeniedVaultException.class,
                () -> documentService.downloadCurrentDocument(viewer, doc.documentUuid(), null));

        // Upgrade to DOWNLOAD -> download succeeds
        UpdatePermissionRequest up = new UpdatePermissionRequest();
        up.setPermissionType(PermissionType.DOWNLOAD);
        sharingService.updatePermission(owner, share.permissionUuid(), up, null);
        var dl = documentService.downloadCurrentDocument(viewer, doc.documentUuid(), null);
        assertArrayEquals(payload, dl.data());

        // 18. Expired permission rejected
        DocumentPermission permEntity = permissionRepository.findByPermissionUuid(share.permissionUuid()).orElseThrow();
        permEntity.setExpiresAt(Instant.now().minus(5, ChronoUnit.MINUTES));
        permissionRepository.save(permEntity);
        assertThrows(AccessDeniedVaultException.class,
                () -> documentService.previewDocument(viewer, doc.documentUuid(), null));

        // Restore non-expired and test 19. Revoked permission rejected
        permEntity.setExpiresAt(null);
        permissionRepository.save(permEntity);
        sharingService.revokePermission(owner, share.permissionUuid(), null);
        assertThrows(AccessDeniedVaultException.class,
                () -> documentService.downloadCurrentDocument(viewer, doc.documentUuid(), null));
    }

    @Test
    @Order(10)
    void test20_to_24_versioningAndRecycleBinLifecycle() {
        User user = createOrGetUser("veruser@test.smartvault.local", "Version User");
        byte[] v1Bytes = "Version one content".getBytes(StandardCharsets.UTF_8);
        byte[] v2Bytes = "Version two updated content".getBytes(StandardCharsets.UTF_8);

        DocumentDto doc = documentService.uploadDocument(
                user, new MockMultipartFile("file", "draft.txt", "text/plain", v1Bytes), null, "Draft", null);

        // 20. Version creation
        DocumentVersionDto v2 = documentService.uploadNewVersion(
                user, doc.documentUuid(),
                new MockMultipartFile("file", "draft-v2.txt", "text/plain", v2Bytes),
                "Updated content", null);
        assertEquals(2, v2.versionNumber());

        // 21. Restore v1 creates v3 (history preserved!)
        DocumentVersionDto v3 = documentService.restoreVersion(user, doc.documentUuid(), 1, null);
        assertEquals(3, v3.versionNumber());
        assertEquals(1, v3.restoredFromVersion());
        assertArrayEquals(v1Bytes, documentService.downloadCurrentDocument(user, doc.documentUuid(), null).data());
        assertEquals(3, documentService.getVersionHistory(user, doc.documentUuid(), null).size());

        // Save storage paths to verify permanent deletion
        Document docEntity = documentRepository.findByDocumentUuid(doc.documentUuid()).orElseThrow();
        List<Path> encPaths = versionRepository.findByDocumentIdOrderByVersionNumberDesc(docEntity.getId()).stream()
                .map(v -> storageService.resolveSafePath(v.getStoragePath()))
                .toList();

        // 22. Soft delete blocks normal access
        documentService.softDeleteDocument(user, doc.documentUuid(), null);
        assertThrows(RuntimeException.class, () -> documentService.downloadCurrentDocument(user, doc.documentUuid(), null));

        // 23. Recycle-bin restoration restores access
        documentService.restoreDocument(user, doc.documentUuid(), null);
        assertArrayEquals(v1Bytes, documentService.downloadCurrentDocument(user, doc.documentUuid(), null).data());

        // 24. Permanent deletion removes encrypted files from disk & frees quota
        long usedBefore = quotaService.getOrCreateQuota(user).getUsedBytes();
        documentService.softDeleteDocument(user, doc.documentUuid(), null);
        documentService.permanentDeleteDocument(user, doc.documentUuid(), null);
        long usedAfter = quotaService.getOrCreateQuota(user).getUsedBytes();
        assertTrue(usedAfter < usedBefore);
        for (Path p : encPaths) {
            assertFalse(Files.exists(p), "Encrypted blob should be removed after permanent deletion: " + p);
        }
    }

    @Test
    @Order(11)
    void test25_and_26_auditLogsAndPdfReports() {
        User admin = userRepository.findByEmailIgnoreCase("admin@test.smartvault.local").orElseThrow();
        User alice = createOrGetUser("alice@test.smartvault.local", "Alice Tester");

        assertTrue(auditLogRepository.count() > 0);

        byte[] userInv = pdfReportService.generateUserDocumentInventory(alice, null);
        byte[] userStor = pdfReportService.generateUserStorageReport(alice, null);
        byte[] userAct = pdfReportService.generateUserActivityReport(alice, null);
        byte[] admUsers = pdfReportService.generateAdminUserStatsReport(admin, null);
        byte[] admStor = pdfReportService.generateAdminStorageReport(admin, null);
        byte[] admSec = pdfReportService.generateAdminSecurityReport(admin, null);
        byte[] admAudit = pdfReportService.generateAdminAuditSummaryReport(admin, null);

        for (byte[] pdf : List.of(userInv, userStor, userAct, admUsers, admStor, admSec, admAudit)) {
            assertTrue(pdf.length > 500);
            assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
        }
    }

    @Test
    @Order(12)
    void test28_disabledAccountCannotAccessApplication() throws Exception {
        User target = createOrGetUser("disableme@test.smartvault.local", "Disable Me");
        User admin = userRepository.findByEmailIgnoreCase("admin@test.smartvault.local").orElseThrow();

        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", target.getEmail())
                        .param("password", "StrongPass@123"))
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession();

        // Admin disables user while session is active
        adminService.setUserActiveStatus(admin, target.getUserUuid(), false, null);

        // Existing session is immediately rejected!
        mockMvc.perform(get("/api/users/me").session(session))
                .andExpect(status().isUnauthorized());

        // Subsequent login fails
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", target.getEmail())
                        .param("password", "StrongPass@123"))
                .andExpect(redirectedUrl("/login?error=true"));
    }

    @Test
    @Order(13)
    void test29_concurrentUploadsCannotBypassQuota() throws Exception {
        User user = createOrGetUser("race@test.smartvault.local", "Race User");
        StorageQuota quota = quotaService.getOrCreateQuota(user);
        quota.setQuotaBytes(150); // room for ONLY ONE 100-byte file!
        quota.setUsedBytes(0);
        quotaRepository.saveAndFlush(quota);

        byte[] payload = "X".repeat(100).getBytes(StandardCharsets.UTF_8);
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            int idx = i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    MockMultipartFile f = new MockMultipartFile("file", "f" + idx + ".txt", "text/plain", payload);
                    documentService.uploadDocument(user, f, null, "Concurrent " + idx, null);
                    succeeded.incrementAndGet();
                } catch (QuotaExceededException ex) {
                    rejected.incrementAndGet();
                } catch (Exception ex) {
                    // lock/contention error also safely prevents quota bypass
                    rejected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();
        done.await();
        pool.shutdown();

        assertEquals(1, succeeded.get(), "Exactly one 100-byte upload must succeed within 150-byte quota");
        assertEquals(threads - 1, rejected.get());
        assertTrue(quotaService.getOrCreateQuota(user).getUsedBytes() <= 150);
    }

    @Test
    @Order(14)
    void test30_folderTraversalAndCircularHierarchyRejected() {
        User user = createOrGetUser("folderuser@test.smartvault.local", "Folder User");
        assertThrows(BadRequestException.class, () -> folderService.createFolder(user, "../evil", null, null));

        FolderDto parent = folderService.createFolder(user, "Parent", null, null);
        FolderDto child = folderService.createFolder(user, "Child", parent.folderUuid(), null);

        // Moving parent into its own child must be rejected
        assertThrows(BadRequestException.class,
                () -> folderService.moveFolder(user, parent.folderUuid(), child.folderUuid(), null));
    }
}
