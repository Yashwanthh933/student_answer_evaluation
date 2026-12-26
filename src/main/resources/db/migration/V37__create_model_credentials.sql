CREATE TABLE model_credentials (
    api_key_env_name VARCHAR(120) PRIMARY KEY
        CHECK (api_key_env_name ~ '^[A-Z][A-Z0-9_]{0,119}$'),
    nonce BYTEA NOT NULL CHECK (OCTET_LENGTH(nonce) = 12),
    ciphertext BYTEA NOT NULL CHECK (OCTET_LENGTH(ciphertext) >= 16),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
