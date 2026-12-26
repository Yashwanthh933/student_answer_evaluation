package com.answerscripts.admin;

import java.util.List;
import java.util.Optional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class ModelSettingsService {

    private final JdbcTemplate jdbcTemplate;
    private final ModelCatalog modelCatalog;
    private final ModelCredentialProvider credentialProvider;

    public ModelSettingsService(
            JdbcTemplate jdbcTemplate, ModelCatalog modelCatalog, ModelCredentialProvider credentialProvider) {
        this.jdbcTemplate = jdbcTemplate;
        this.modelCatalog = modelCatalog;
        this.credentialProvider = credentialProvider;
    }

    public SettingsView getSettings() {
        String selectedModelId = jdbcTemplate.query(
                        "SELECT selected_model_id FROM model_settings WHERE id = 1",
                        resultSet -> resultSet.next() ? resultSet.getString("selected_model_id") : null);
        List<ModelOption> models = modelCatalog.models().stream().map(this::modelOption).toList();
        return new SettingsView(models, selectedModelId);
    }

    public SettingsView selectModel(String modelId) {
        ModelDefinition model = modelCatalog.find(modelId);
        if (model == null) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose a model from the available list.");
        }
        if (!credentialStatus(model.apiKeyEnv()).configured()) {
            throw new ResponseStatusException(BAD_REQUEST, "This model is unavailable because its API key is missing.");
        }

        jdbcTemplate.update("""
                INSERT INTO model_settings (id, selected_model_id)
                VALUES (1, ?)
                ON CONFLICT (id) DO UPDATE
                SET selected_model_id = EXCLUDED.selected_model_id,
                    updated_at = CURRENT_TIMESTAMP
                """, modelId);
        return getSettings();
    }

    public SettingsView saveCredential(String modelId, String rawKey, Authentication authentication) {
        requireSuperAdmin(authentication);
        ModelDefinition model = requireModel(modelId);
        if (rawKey == null || rawKey.isBlank() || rawKey.length() > 4096) {
            throw new ResponseStatusException(BAD_REQUEST, "Enter a valid provider API key.");
        }
        try {
            credentialProvider.save(model.apiKeyEnv(), rawKey.strip());
        } catch (ModelCredentialException exception) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Credential encryption is unavailable. Configure MODEL_CREDENTIAL_MASTER_KEY.");
        }
        return getSettings();
    }

    public SettingsView clearCredential(String modelId, Authentication authentication) {
        requireSuperAdmin(authentication);
        ModelDefinition model = requireModel(modelId);
        credentialProvider.clear(model.apiKeyEnv());
        return getSettings();
    }

    private ModelDefinition requireModel(String modelId) {
        ModelDefinition model = modelCatalog.find(modelId);
        if (model == null) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose a model from the available list.");
        }
        return model;
    }

    private void requireSuperAdmin(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities().stream()
                .noneMatch(authority -> authority.getAuthority().equals("ROLE_SUPER_ADMIN"))) {
            throw new AccessDeniedException("You do not have permission to manage provider credentials.");
        }
    }

    private CredentialStatus credentialStatus(String environmentVariable) {
        try {
            Optional<String> key = credentialProvider.resolve(environmentVariable);
            if (key.isEmpty()) return new CredentialStatus(false, null);
            return new CredentialStatus(true, maskedPreview(key.get()));
        } catch (ModelCredentialException exception) {
            return new CredentialStatus(false, null);
        }
    }

    private ModelOption modelOption(ModelDefinition model) {
        CredentialStatus status = credentialStatus(model.apiKeyEnv());
        return new ModelOption(model.id(), model.provider(), model.modelName(), model.endpoint(), model.apiKeyEnv(),
                model.canReadImages(), status.configured(), status.maskedPreview());
    }

    private String maskedPreview(String key) {
        if (key.length() <= 4) return "••••";
        return "••••" + key.substring(key.length() - 4);
    }

    public record ModelOption(
            String id,
            String provider,
            String modelName,
            String endpoint,
            String apiKeyEnv,
            boolean canReadImages,
            boolean apiKeyPresent,
            String apiKeyPreview) {
        public ModelOption(
                String id,
                String provider,
                String modelName,
                String endpoint,
                String apiKeyEnv,
                boolean canReadImages,
                boolean apiKeyPresent) {
            this(id, provider, modelName, endpoint, apiKeyEnv, canReadImages, apiKeyPresent, null);
        }
    }

    private record CredentialStatus(boolean configured, String maskedPreview) {}

    public record SettingsView(List<ModelOption> models, String selectedModelId) {
    }
}
