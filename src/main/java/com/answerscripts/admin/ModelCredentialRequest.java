package com.answerscripts.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModelCredentialRequest(
        @NotBlank(message = "Enter a provider API key.")
        @Size(max = 4096, message = "The provider API key is too long.")
        String apiKey) {
}
