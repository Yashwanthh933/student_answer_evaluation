package com.answerscripts.admin;

import java.util.Optional;

public interface ModelCredentialProvider {

    Optional<String> resolve(String apiKeyEnvName);

    void save(String apiKeyEnvName, String rawKey);

    void clear(String apiKeyEnvName);

    boolean isConfigured(String apiKeyEnvName);
}
