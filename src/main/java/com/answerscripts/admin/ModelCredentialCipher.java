package com.answerscripts.admin;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

@Component
public class ModelCredentialCipher {

    private static final int KEY_LENGTH_BYTES = 32;
    private static final int NONCE_LENGTH_BYTES = 12;
    private static final int AUTH_TAG_LENGTH_BITS = 128;
    private final byte[] masterKey;
    private final SecureRandom random = new SecureRandom();

    public ModelCredentialCipher(ModelCredentialProperties properties) {
        String configuredMasterKey = properties.masterKey();
        if (configuredMasterKey == null || configuredMasterKey.isBlank()) {
            masterKey = null;
            return;
        }

        try {
            byte[] decoded = Base64.getDecoder().decode(configuredMasterKey);
            if (decoded.length != KEY_LENGTH_BYTES) {
                Arrays.fill(decoded, (byte) 0);
                throw new IllegalArgumentException("The master key must decode to 32 bytes.");
            }
            masterKey = decoded;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "MODEL_CREDENTIAL_MASTER_KEY must be a Base64-encoded 32-byte key.", exception);
        }
    }

    EncryptedCredential encrypt(String apiKeyEnvName, String rawKey) {
        requireMasterKey();
        byte[] nonce = new byte[NONCE_LENGTH_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(AUTH_TAG_LENGTH_BITS, nonce));
            cipher.updateAAD(apiKeyEnvName.getBytes(StandardCharsets.UTF_8));
            byte[] ciphertext = cipher.doFinal(rawKey.getBytes(StandardCharsets.UTF_8));
            return new EncryptedCredential(nonce, ciphertext);
        } catch (GeneralSecurityException exception) {
            throw new ModelCredentialException("Could not encrypt the provider credential.", exception);
        }
    }

    String decrypt(String apiKeyEnvName, EncryptedCredential encrypted) {
        requireMasterKey();
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(AUTH_TAG_LENGTH_BITS, encrypted.nonce()));
            cipher.updateAAD(apiKeyEnvName.getBytes(StandardCharsets.UTF_8));
            byte[] plaintext = cipher.doFinal(encrypted.ciphertext());
            try {
                return new String(plaintext, StandardCharsets.UTF_8);
            } finally {
                Arrays.fill(plaintext, (byte) 0);
            }
        } catch (GeneralSecurityException exception) {
            throw new ModelCredentialException("Could not decrypt the stored provider credential.", exception);
        }
    }

    private void requireMasterKey() {
        if (masterKey == null) {
            throw new ModelCredentialException(
                    "MODEL_CREDENTIAL_MASTER_KEY is required to access stored provider credentials.");
        }
    }

    record EncryptedCredential(byte[] nonce, byte[] ciphertext) {}
}
