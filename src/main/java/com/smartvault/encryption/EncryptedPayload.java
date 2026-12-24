package com.smartvault.encryption;

public record EncryptedPayload(
        byte[] ciphertext,
        String fileIvBase64,
        String wrappedDekBase64,
        String dekIvBase64,
        String masterKeyVersion,
        String sha256Checksum,
        String algorithm
) {
}
