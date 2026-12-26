package com.answerscripts.admin;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class ModelSettingsController {

    private final ModelSettingsService modelSettingsService;

    public ModelSettingsController(ModelSettingsService modelSettingsService) {
        this.modelSettingsService = modelSettingsService;
    }

    @GetMapping
    ModelSettingsService.SettingsView getSettings() {
        return modelSettingsService.getSettings();
    }

    @PostMapping
    ModelSettingsService.SettingsView selectModel(@RequestBody ModelSelectionRequest request) {
        return modelSettingsService.selectModel(request.modelId());
    }

    @PutMapping("/models/{modelId}/credential")
    ModelSettingsService.SettingsView saveCredential(
            @PathVariable String modelId,
            @Valid @RequestBody ModelCredentialRequest request,
            Authentication authentication) {
        return modelSettingsService.saveCredential(modelId, request.apiKey(), authentication);
    }

    @DeleteMapping("/models/{modelId}/credential")
    ModelSettingsService.SettingsView clearCredential(@PathVariable String modelId, Authentication authentication) {
        return modelSettingsService.clearCredential(modelId, authentication);
    }
}
