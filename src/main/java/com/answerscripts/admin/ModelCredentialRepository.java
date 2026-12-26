package com.answerscripts.admin;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ModelCredentialRepository {

    private final JdbcTemplate jdbcTemplate;

    ModelCredentialRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    Optional<ModelCredentialCipher.EncryptedCredential> find(String apiKeyEnvName) {
        List<ModelCredentialCipher.EncryptedCredential> credentials = jdbcTemplate.query("""
                SELECT nonce, ciphertext
                FROM model_credentials
                WHERE api_key_env_name = ?
                """, (resultSet, rowNumber) -> new ModelCredentialCipher.EncryptedCredential(
                resultSet.getBytes("nonce"), resultSet.getBytes("ciphertext")), apiKeyEnvName);
        return credentials.stream().findFirst();
    }

    void save(String apiKeyEnvName, ModelCredentialCipher.EncryptedCredential encrypted) {
        jdbcTemplate.update("""
                INSERT INTO model_credentials (api_key_env_name, nonce, ciphertext)
                VALUES (?, ?, ?)
                ON CONFLICT (api_key_env_name) DO UPDATE
                SET nonce = EXCLUDED.nonce,
                    ciphertext = EXCLUDED.ciphertext,
                    updated_at = CURRENT_TIMESTAMP
                """, apiKeyEnvName, encrypted.nonce(), encrypted.ciphertext());
    }

    void clear(String apiKeyEnvName) {
        jdbcTemplate.update("DELETE FROM model_credentials WHERE api_key_env_name = ?", apiKeyEnvName);
    }
}
