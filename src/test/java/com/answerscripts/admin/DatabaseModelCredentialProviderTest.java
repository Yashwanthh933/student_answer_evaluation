package com.answerscripts.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class DatabaseModelCredentialProviderTest {

    private static final String KEY_ENV_NAME = "OPENAI_API_KEY";
    private static final String ENVIRONMENT_KEY = "environment-key-value";
    private static final String DATABASE_KEY = "database-key-value";
    private static final String MASTER_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void resolvesDatabaseCredentialBeforeEnvironmentFallback() {
        ModelCredentialRepository repository = mock(ModelCredentialRepository.class);
        ModelCredentialCipher cipher = cipher();
        ModelCredentialCipher.EncryptedCredential stored = cipher.encrypt(KEY_ENV_NAME, DATABASE_KEY);
        when(repository.find(KEY_ENV_NAME)).thenReturn(Optional.of(stored));
        DatabaseModelCredentialProvider provider = provider(repository, cipher,
                Map.of(KEY_ENV_NAME, ENVIRONMENT_KEY)::get);

        assertEquals(Optional.of(DATABASE_KEY), provider.resolve(KEY_ENV_NAME));
    }

    @Test
    void fallsBackToEnvironmentOnlyWhenNoDatabaseCredentialExists() {
        ModelCredentialRepository repository = mock(ModelCredentialRepository.class);
        when(repository.find(KEY_ENV_NAME)).thenReturn(Optional.empty());
        DatabaseModelCredentialProvider provider = provider(repository, cipher(),
                Map.of(KEY_ENV_NAME, ENVIRONMENT_KEY)::get);

        assertEquals(Optional.of(ENVIRONMENT_KEY), provider.resolve(KEY_ENV_NAME));
    }

    @Test
    void doesNotFallBackToEnvironmentWhenDatabaseCredentialCannotBeDecrypted() {
        ModelCredentialRepository repository = mock(ModelCredentialRepository.class);
        ModelCredentialCipher.EncryptedCredential corrupt =
                new ModelCredentialCipher.EncryptedCredential(new byte[12], new byte[16]);
        when(repository.find(KEY_ENV_NAME)).thenReturn(Optional.of(corrupt));
        DatabaseModelCredentialProvider provider = provider(repository, cipher(),
                Map.of(KEY_ENV_NAME, ENVIRONMENT_KEY)::get);

        assertThrows(ModelCredentialException.class, () -> provider.resolve(KEY_ENV_NAME));
    }

    @Test
    void savesEncryptedBytesAndClearRemovesOnlyTheDatabaseOverride() {
        ModelCredentialRepository repository = mock(ModelCredentialRepository.class);
        ModelCredentialCipher cipher = cipher();
        DatabaseModelCredentialProvider provider = provider(repository, cipher,
                Map.of(KEY_ENV_NAME, ENVIRONMENT_KEY)::get);

        provider.save(KEY_ENV_NAME, DATABASE_KEY);
        org.mockito.ArgumentCaptor<ModelCredentialCipher.EncryptedCredential> saved =
                org.mockito.ArgumentCaptor.forClass(ModelCredentialCipher.EncryptedCredential.class);
        verify(repository).save(org.mockito.ArgumentMatchers.eq(KEY_ENV_NAME), saved.capture());
        assertEquals(DATABASE_KEY, cipher.decrypt(KEY_ENV_NAME, saved.getValue()));
        assertFalse(new String(saved.getValue().ciphertext(), java.nio.charset.StandardCharsets.UTF_8)
                .contains(DATABASE_KEY));

        when(repository.find(KEY_ENV_NAME)).thenReturn(Optional.empty());
        provider.clear(KEY_ENV_NAME);

        verify(repository).clear(KEY_ENV_NAME);
        assertEquals(Optional.of(ENVIRONMENT_KEY), provider.resolve(KEY_ENV_NAME));
    }

    @Test
    void encryptionUsesDistinctNoncesAndRejectsTamperedCiphertext() {
        ModelCredentialCipher cipher = cipher();
        ModelCredentialCipher.EncryptedCredential first = cipher.encrypt(KEY_ENV_NAME, DATABASE_KEY);
        ModelCredentialCipher.EncryptedCredential second = cipher.encrypt(KEY_ENV_NAME, DATABASE_KEY);

        assertFalse(java.util.Arrays.equals(first.nonce(), second.nonce()));
        assertFalse(java.util.Arrays.equals(first.ciphertext(), second.ciphertext()));
        assertEquals(DATABASE_KEY, cipher.decrypt(KEY_ENV_NAME, first));

        byte[] tampered = first.ciphertext().clone();
        tampered[0] ^= 1;
        assertThrows(ModelCredentialException.class, () -> cipher.decrypt(KEY_ENV_NAME,
                new ModelCredentialCipher.EncryptedCredential(first.nonce(), tampered)));
        assertThrows(ModelCredentialException.class, () -> cipher.decrypt("GEMINI_API_KEY", first));
    }

    @Test
    void rejectsInvalidMasterKeyAndInvalidEnvironmentVariableNames() {
        assertThrows(IllegalStateException.class,
                () -> new ModelCredentialCipher(new ModelCredentialProperties("not-base64-or-32-bytes")));

        DatabaseModelCredentialProvider provider = provider(mock(ModelCredentialRepository.class), cipher(),
                ignored -> null);
        assertThrows(IllegalArgumentException.class, () -> provider.resolve("openai_api_key"));
        assertThrows(IllegalArgumentException.class, () -> provider.save(KEY_ENV_NAME, "   "));
    }

    @Test
    void isConfiguredReflectsResolvedCredential() {
        ModelCredentialRepository repository = mock(ModelCredentialRepository.class);
        when(repository.find(KEY_ENV_NAME)).thenReturn(Optional.empty());
        DatabaseModelCredentialProvider configured = provider(repository, cipher(),
                Map.of(KEY_ENV_NAME, ENVIRONMENT_KEY)::get);
        DatabaseModelCredentialProvider missing = provider(repository, cipher(), ignored -> null);

        assertTrue(configured.isConfigured(KEY_ENV_NAME));
        assertFalse(missing.isConfigured(KEY_ENV_NAME));
    }

    private static ModelCredentialCipher cipher() {
        return new ModelCredentialCipher(new ModelCredentialProperties(MASTER_KEY));
    }

    private static DatabaseModelCredentialProvider provider(
            ModelCredentialRepository repository,
            ModelCredentialCipher cipher,
            java.util.function.Function<String, String> environmentLookup) {
        return new DatabaseModelCredentialProvider(repository, cipher, environmentLookup);
    }
}
