package com.smartvault.encryption;

import com.smartvault.config.EncryptionProperties;
import com.smartvault.exception.EncryptionException;
import com.smartvault.exception.IntegrityVerificationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * Server-side authenticated envelope encryption engine using AES-256-GCM.
 *
 * Security model:
 * - Each document version gets a unique 256-bit Data Encryption Key (DEK).
 * - Plaintext file bytes are encrypted with AES-256-GCM (96-bit random IV, 128-bit auth tag)
 *   and AAD bound to the document UUID, version UUID, and version number.
 * - The DEK is wrapped using the environment-supplied 256-bit Master Key (KEK) with a separate
 *   96-bit random IV, 128-bit auth tag, and AAD bound to the document UUID, version UUID, and key version.
 * - SHA-256 of the plaintext is computed before encryption and verified in constant time after decryption.
 *
 * Note: This provides server-side encryption at rest, NOT zero-knowledge end-to-end encryption.
 */
@Service
public class AesGcmEncryptionService {

    private static final Logger log = LoggerFactory.getLogger(AesGcmEncryptionService.class);

    public static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_SIZE_BITS = 256;
    private static final int KEY_SIZE_BYTES = 32;
    private static final int GCM_IV_LENGTH_BYTES = 12; // 96 bits
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private final EncryptionProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, SecretKey> masterKeys = new HashMap<>();
    private final String activeKeyVersion;
    private final boolean masterKeyConfigured;

    public AesGcmEncryptionService(EncryptionProperties properties) {
        this.properties = properties;
        this.activeKeyVersion = (properties.getMasterKeyVersion() == null || properties.getMasterKeyVersion().isBlank())
                ? "v1"
                : properties.getMasterKeyVersion().trim();
        boolean configured = false;

        if (properties.getMasterKey() != null && !properties.getMasterKey().isBlank()) {
            SecretKey activeKey = decodeAndValidateKey(properties.getMasterKey().trim(), activeKeyVersion);
            masterKeys.put(activeKeyVersion, activeKey);
            configured = true;
            log.info("SmartVault AES-256-GCM encryption initialized with active key version '{}'.", activeKeyVersion);
        } else {
            log.error("SMARTVAULT_MASTER_KEY is not configured. Encryption and decryption operations will fail securely until configured.");
        }

        if (properties.getPreviousMasterKeys() != null && !properties.getPreviousMasterKeys().isBlank()) {
            String[] entries = properties.getPreviousMasterKeys().split(",");
            for (String entry : entries) {
                String trimmed = entry.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                if (eq <= 0 || eq == trimmed.length() - 1) {
                    throw new EncryptionException("Invalid format in SMARTVAULT_PREVIOUS_MASTER_KEYS; expected 'version=base64key'.");
                }
                String ver = trimmed.substring(0, eq).trim();
                String b64 = trimmed.substring(eq + 1).trim();
                masterKeys.put(ver, decodeAndValidateKey(b64, ver));
                log.info("Loaded previous master key version '{}' for read/decryption support.", ver);
            }
        }

        this.masterKeyConfigured = configured;
    }

    public boolean isMasterKeyConfigured() {
        return masterKeyConfigured;
    }

    public String getActiveKeyVersion() {
        return activeKeyVersion;
    }

    public EncryptedPayload encrypt(byte[] plaintext, String documentUuid, String versionUuid, int versionNumber) {
        if (plaintext == null) {
            throw new EncryptionException("Cannot encrypt null payload.");
        }
        SecretKey masterKey = getMasterKey(activeKeyVersion);
        String sha256Hex = computeSha256Hex(plaintext);

        byte[] dekBytes = null;
        try {
            KeyGenerator keyGen = KeyGenerator.getInstance("AES");
            keyGen.init(KEY_SIZE_BITS, secureRandom);
            SecretKey dek = keyGen.generateKey();
            dekBytes = dek.getEncoded();

            // 1. Encrypt plaintext file with DEK
            byte[] fileIv = generateNonce();
            byte[] fileAad = buildFileAad(documentUuid, versionUuid, versionNumber);
            Cipher fileCipher = Cipher.getInstance(ALGORITHM);
            fileCipher.init(Cipher.ENCRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, fileIv));
            fileCipher.updateAAD(fileAad);
            byte[] ciphertext = fileCipher.doFinal(plaintext);

            // 2. Wrap DEK with active Master Key (KEK)
            byte[] dekIv = generateNonce();
            byte[] dekAad = buildDekAad(documentUuid, versionUuid, activeKeyVersion);
            Cipher wrapCipher = Cipher.getInstance(ALGORITHM);
            wrapCipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, dekIv));
            wrapCipher.updateAAD(dekAad);
            byte[] wrappedDek = wrapCipher.doFinal(dekBytes);

            Base64.Encoder encoder = Base64.getEncoder();
            return new EncryptedPayload(
                    ciphertext,
                    encoder.encodeToString(fileIv),
                    encoder.encodeToString(wrappedDek),
                    encoder.encodeToString(dekIv),
                    activeKeyVersion,
                    sha256Hex,
                    ALGORITHM
            );
        } catch (GeneralSecurityException ex) {
            throw new EncryptionException("Failed to encrypt document payload.", ex);
        } finally {
            if (dekBytes != null) {
                Arrays.fill(dekBytes, (byte) 0);
            }
        }
    }

    public byte[] decrypt(byte[] ciphertext,
                          String fileIvBase64,
                          String wrappedDekBase64,
                          String dekIvBase64,
                          String masterKeyVersion,
                          String expectedSha256Hex,
                          String documentUuid,
                          String versionUuid,
                          int versionNumber) {
        if (ciphertext == null || ciphertext.length == 0) {
            throw new IntegrityVerificationException("Encrypted payload is missing or empty.");
        }
        SecretKey masterKey = getMasterKey(masterKeyVersion);
        Base64.Decoder decoder = Base64.getDecoder();
        byte[] dekBytes = null;

        try {
            byte[] wrappedDek = decoder.decode(wrappedDekBase64);
            byte[] dekIv = decoder.decode(dekIvBase64);
            byte[] fileIv = decoder.decode(fileIvBase64);

            // 1. Unwrap DEK using matching master key version
            byte[] dekAad = buildDekAad(documentUuid, versionUuid, masterKeyVersion);
            Cipher unwrapCipher = Cipher.getInstance(ALGORITHM);
            unwrapCipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, dekIv));
            unwrapCipher.updateAAD(dekAad);
            dekBytes = unwrapCipher.doFinal(wrappedDek);
            if (dekBytes.length != KEY_SIZE_BYTES) {
                throw new IntegrityVerificationException("Unwrapped data encryption key has invalid length.");
            }
            SecretKey dek = new SecretKeySpec(dekBytes, "AES");

            // 2. Decrypt file content and verify GCM authentication tag + AAD
            byte[] fileAad = buildFileAad(documentUuid, versionUuid, versionNumber);
            Cipher fileCipher = Cipher.getInstance(ALGORITHM);
            fileCipher.init(Cipher.DECRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, fileIv));
            fileCipher.updateAAD(fileAad);
            byte[] plaintext = fileCipher.doFinal(ciphertext);

            // 3. Verify SHA-256 plaintext integrity checksum in constant time
            String actualChecksum = computeSha256Hex(plaintext);
            byte[] actualBytes = actualChecksum.getBytes(StandardCharsets.UTF_8);
            byte[] expectedBytes = expectedSha256Hex.toLowerCase().getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(actualBytes, expectedBytes)) {
                throw new IntegrityVerificationException("SHA-256 integrity verification failed for document version.");
            }

            return plaintext;
        } catch (AEADBadTagException ex) {
            throw new IntegrityVerificationException("Encrypted document failed GCM authentication tag verification.", ex);
        } catch (IllegalArgumentException ex) {
            throw new IntegrityVerificationException("Encrypted metadata is malformed.", ex);
        } catch (GeneralSecurityException ex) {
            throw new EncryptionException("Failed to decrypt document payload.", ex);
        } finally {
            if (dekBytes != null) {
                Arrays.fill(dekBytes, (byte) 0);
            }
        }
    }

    public String computeSha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new EncryptionException("SHA-256 algorithm unavailable.", ex);
        }
    }

    private SecretKey getMasterKey(String keyVersion) {
        SecretKey key = masterKeys.get(keyVersion);
        if (key == null) {
            throw new EncryptionException("Required encryption master key version is not available.");
        }
        return key;
    }

    private SecretKey decodeAndValidateKey(String base64Key, String versionLabel) {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(base64Key);
            if (keyBytes.length != KEY_SIZE_BYTES) {
                Arrays.fill(keyBytes, (byte) 0);
                throw new EncryptionException(
                        "Invalid master key length for version '" + versionLabel + "': expected 32 bytes (256 bits) Base64-encoded.");
            }
            SecretKey key = new SecretKeySpec(keyBytes, "AES");
            Arrays.fill(keyBytes, (byte) 0);
            return key;
        } catch (IllegalArgumentException ex) {
            throw new EncryptionException("Master key for version '" + versionLabel + "' is not valid Base64.", ex);
        }
    }

    private byte[] generateNonce() {
        byte[] nonce = new byte[GCM_IV_LENGTH_BYTES];
        secureRandom.nextBytes(nonce);
        return nonce;
    }

    private byte[] buildFileAad(String documentUuid, String versionUuid, int versionNumber) {
        String aad = "smartvault|file|" + documentUuid + "|" + versionUuid + "|" + versionNumber;
        return aad.getBytes(StandardCharsets.UTF_8);
    }

    private byte[] buildDekAad(String documentUuid, String versionUuid, String keyVersion) {
        String aad = "smartvault|dek|" + documentUuid + "|" + versionUuid + "|" + keyVersion;
        return aad.getBytes(StandardCharsets.UTF_8);
    }
}
