# SmartVault – Automated Test Case Report

**Execution Environment:** Windows 10 (19045), OpenJDK 25.0.2 LTS (compiled with `--release 21`), Maven 3.9.9 (via Maven Wrapper), Spring Boot 3.5.16, Flyway + H2 (`MODE=MySQL`).

**Result Summary:** `27 tests run, 0 failures, 0 errors, 0 skipped` (`BUILD SUCCESS`) — executed via `.\mvnw.cmd test`.

| # | Mandatory Requirement | Verification Test | Status |
|---|----------------------|-------------------|--------|
| 1 | User registration succeeds | `SmartVaultIntegrationTest.test01_userRegistrationSucceeds` | PASS |
| 2 | Duplicate email registration fails | `SmartVaultIntegrationTest.test02_duplicateEmailRegistrationFails` | PASS |
| 3 | Valid login succeeds | `SmartVaultIntegrationTest.test03_validLoginSucceeds` | PASS |
| 4 | Invalid login fails | `SmartVaultIntegrationTest.test04_invalidLoginFails` | PASS |
| 5 | Unauthorized admin access is blocked | `SmartVaultIntegrationTest.test05_unauthorizedAdminAccessBlocked` | PASS |
| 6 | Valid file upload succeeds | `SmartVaultIntegrationTest.test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection` | PASS |
| 7 | Unsupported file upload fails | `SmartVaultIntegrationTest.test07_and_08_unsupportedAndOversizedUploadFail` + `FileValidationUtilTest` | PASS |
| 8 | Oversized file upload fails | `SmartVaultIntegrationTest.test07_and_08_unsupportedAndOversizedUploadFail` + `FileValidationUtilTest` | PASS |
| 9 | Storage quota enforcement works | `SmartVaultIntegrationTest.test09_and_27_storageQuotaEnforcementAndAdminUpdate` | PASS |
| 10 | Uploaded files are encrypted on disk | `SmartVaultIntegrationTest.test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection` | PASS |
| 11 | Authorized download restores original content | `SmartVaultIntegrationTest.test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection` | PASS |
| 12 | SHA-256 integrity verification succeeds | `SmartVaultIntegrationTest.test06_to_13...` + `AesGcmEncryptionServiceTest` | PASS |
| 13 | Modified encrypted files fail authentication | `SmartVaultIntegrationTest.test06_to_13...` + `AesGcmEncryptionServiceTest` | PASS |
| 14 | Unauthorized file access is blocked (incl. Admin) | `SmartVaultIntegrationTest.test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection` | PASS |
| 15 | URL and document ID manipulation is blocked | `SmartVaultIntegrationTest.test06_to_13_uploadEncryptDownloadIntegrityAndTamperDetection` | PASS |
| 16 | Document sharing works | `SmartVaultIntegrationTest.test16_to_19_sharingViewOnlyExpiredAndRevokedPermissions` | PASS |
| 17 | View-only permissions are enforced | `SmartVaultIntegrationTest.test16_to_19_sharingViewOnlyExpiredAndRevokedPermissions` | PASS |
| 18 | Expired permissions are rejected | `SmartVaultIntegrationTest.test16_to_19_sharingViewOnlyExpiredAndRevokedPermissions` | PASS |
| 19 | Revoked permissions are rejected | `SmartVaultIntegrationTest.test16_to_19_sharingViewOnlyExpiredAndRevokedPermissions` | PASS |
| 20 | Version creation works | `SmartVaultIntegrationTest.test20_to_24_versioningAndRecycleBinLifecycle` | PASS |
| 21 | Previous version restoration works | `SmartVaultIntegrationTest.test20_to_24_versioningAndRecycleBinLifecycle` | PASS |
| 22 | Soft deletion works | `SmartVaultIntegrationTest.test20_to_24_versioningAndRecycleBinLifecycle` | PASS |
| 23 | Recycle-bin restoration works | `SmartVaultIntegrationTest.test20_to_24_versioningAndRecycleBinLifecycle` | PASS |
| 24 | Permanent deletion works (removes `.enc` & frees quota) | `SmartVaultIntegrationTest.test20_to_24_versioningAndRecycleBinLifecycle` | PASS |
| 25 | Audit events are recorded | `SmartVaultIntegrationTest.test25_and_26_auditLogsAndPdfReports` | PASS |
| 26 | PDF report generation works (all 7 reports) | `SmartVaultIntegrationTest.test25_and_26_auditLogsAndPdfReports` | PASS |
| 27 | Admin storage quota updates work | `SmartVaultIntegrationTest.test09_and_27_storageQuotaEnforcementAndAdminUpdate` | PASS |
| 28 | Disabled accounts cannot access app (active session revoked) | `SmartVaultIntegrationTest.test28_disabledAccountCannotAccessApplication` | PASS |
| 29 | Concurrent uploads cannot bypass quotas | `SmartVaultIntegrationTest.test29_concurrentUploadsCannotBypassQuota` | PASS |
| 30 | Folder traversal, malicious filenames & circular moves rejected | `SmartVaultIntegrationTest.test30_folderTraversalAndCircularHierarchyRejected` + `FileValidationUtilTest` | PASS |

## Note on Testcontainers MySQL 8.4 Test
`MySqlTestcontainersIT` is implemented using `@Testcontainers(disabledWithoutDocker = true)` with `mysql:8.4`. During this environment check, Docker Desktop Linux Engine was not running, so live container execution could not run here. Start Docker Desktop and run `.\mvnw.cmd test -Dtest=MySqlTestcontainersIT` to verify against a live MySQL 8.4 container.
