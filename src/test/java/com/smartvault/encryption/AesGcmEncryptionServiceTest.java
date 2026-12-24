package com.smartvault.encryption;

import com.smartvault.config.EncryptionProperties;
import com.smartvault.exception.EncryptionException;
import com.smartvault.exception.IntegrityVerificationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class AesGcmEncryptionServiceTest {

    private AesGcmEncryptionService service;

    @BeforeEach
    void setUp() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        EncryptionProperties props = new EncryptionProperties();
        props.setMasterKey(Base64.getEncoder().encodeToString(key));
        props.setMasterKeyVersion("v1");
        service = new AesGcmEncryptionService(props);
    }

    @Test
    void encryptAndDecryptRoundTripSucceeds() {
        byte[] plaintext = "Confidential SmartVault contract content.".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(plaintext, "doc-uuid-1", "ver-uuid-1", 1);

        assertNotNull(payload.ciphertext());
        assertFalse(java.util.Arrays.equals(plaintext, payload.ciphertext()));
        assertEquals("AES/GCM/NoPadding", payload.algorithm());
        assertEquals("v1", payload.masterKeyVersion());
        assertEquals(64, payload.sha256Checksum().length());

        byte[] decrypted = service.decrypt(
                payload.ciphertext(), payload.fileIvBase64(), payload.wrappedDekBase64(),
                payload.dekIvBase64(), payload.masterKeyVersion(), payload.sha256Checksum(),
                "doc-uuid-1", "ver-uuid-1", 1);

        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void encryptUsesUniqueNoncesAndWrappedDeksPerOperation() {
        byte[] plaintext = "Same plaintext".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload p1 = service.encrypt(plaintext, "doc-1", "ver-1", 1);
        EncryptedPayload p2 = service.encrypt(plaintext, "doc-1", "ver-2", 2);

        assertNotEquals(p1.fileIvBase64(), p2.fileIvBase64());
        assertNotEquals(p1.dekIvBase64(), p2.dekIvBase64());
        assertNotEquals(p1.wrappedDekBase64(), p2.wrappedDekBase64());
    }

    @Test
    void modifiedCiphertextFailsGcmAuthentication() {
        byte[] plaintext = "Integrity critical document".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(plaintext, "doc-2", "ver-2", 1);

        byte[] tampered = payload.ciphertext().clone();
        tampered[0] ^= 0x01;

        assertThrows(IntegrityVerificationException.class, () -> service.decrypt(
                tampered, payload.fileIvBase64(), payload.wrappedDekBase64(),
                payload.dekIvBase64(), payload.masterKeyVersion(), payload.sha256Checksum(),
                "doc-2", "ver-2", 1));
    }

    @Test
    void swappedDocumentUuidFailsAadBinding() {
        byte[] plaintext = "Bound to doc-A".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(plaintext, "doc-A", "ver-1", 1);

        assertThrows(IntegrityVerificationException.class, () -> service.decrypt(
                payload.ciphertext(), payload.fileIvBase64(), payload.wrappedDekBase64(),
                payload.dekIvBase64(), payload.masterKeyVersion(), payload.sha256Checksum(),
                "doc-B", "ver-1", 1));
    }

    @Test
    void wrongChecksumFailsIntegrityVerification() {
        byte[] plaintext = "Checksum test".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(plaintext, "doc-3", "ver-3", 1);
        String wrongHash = "0".repeat(64);

        assertThrows(IntegrityVerificationException.class, () -> service.decrypt(
                payload.ciphertext(), payload.fileIvBase64(), payload.wrappedDekBase64(),
                payload.dekIvBase64(), payload.masterKeyVersion(), wrongHash,
                "doc-3", "ver-3", 1));
    }

    @Test
    void invalidMasterKeyLengthFailsSecurely() {
        EncryptionProperties bad = new EncryptionProperties();
        bad.setMasterKey(Base64.getEncoder().encodeToString(new byte[16])); // only 128-bit
        assertThrows(EncryptionException.class, () -> new AesGcmEncryptionService(bad));
    }

    @Test
    void missingMasterKeyFailsEncryptSecurely() {
        EncryptionProperties empty = new EncryptionProperties();
        AesGcmEncryptionService unconfigured = new AesGcmEncryptionService(empty);
        assertFalse(unconfigured.isMasterKeyConfigured());
        assertThrows(EncryptionException.class, () -> unconfigured.encrypt(new byte[]{1, 2, 3}, "d", "v", 1));
    }
}
