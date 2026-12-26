package com.answerscripts.admin;

import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DatabaseModelCredentialProvider implements ModelCredentialProvider {

    private static final Pattern ENVIRONMENT_VARIABLE_NAME = Pattern.compile("[A-Z][A-Z0-9_]{0,119}");

    private final ModelCredentialRepository repository;
    private final ModelCredentialCipher cipher;
    private final Function<String, String> environmentLookup;

    @Autowired
    public DatabaseModelCredentialProvider(ModelCredentialRepository repository, ModelCredentialCipher cipher) {
        this(repository, cipher, System::getenv);
    }

    DatabaseModelCredentialProvider(
            ModelCredentialRepository repository,
            ModelCredentialCipher cipher,
            Function<String, String> environmentLookup) {
        this.repository = repository;
        this.cipher = cipher;
        this.environmentLookup = environmentLookup;
    }

    @Override
    public Optional<String> resolve(String apiKeyEnvName) {
        String name = validateEnvironmentVariableName(apiKeyEnvName);
        Optional<ModelCredentialCipher.EncryptedCredential> stored = repository.find(name);
        if (stored.isPresent()) {
            String decrypted = cipher.decrypt(name, stored.get());
            return decrypted.isBlank() ? Optional.empty() : Optional.of(decrypted);
        }
        return Optional.ofNullable(environmentLookup.apply(name)).filter(value -> !value.isBlank());
    }

    @Override
    public void save(String apiKeyEnvName, String rawKey) {
        String name = validateEnvironmentVariableName(apiKeyEnvName);
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("The provider key must not be blank.");
        }
        repository.save(name, cipher.encrypt(name, rawKey));
    }

    @Override
    public void clear(String apiKeyEnvName) {
        repository.clear(validateEnvironmentVariableName(apiKeyEnvName));
    }

    @Override
    public boolean isConfigured(String apiKeyEnvName) {
        return resolve(apiKeyEnvName).isPresent();
    }

    private String validateEnvironmentVariableName(String apiKeyEnvName) {
        if (apiKeyEnvName == null || !ENVIRONMENT_VARIABLE_NAME.matcher(apiKeyEnvName).matches()) {
            throw new IllegalArgumentException("The provider environment-variable name is invalid.");
        }
        return apiKeyEnvName;
    }
}
