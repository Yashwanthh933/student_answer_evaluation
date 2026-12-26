package com.answerscripts.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class ModelSettingsServiceCredentialTest {

    @Test
    void modelSettingsExposeOnlyMaskedCredentialPreview() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ModelCatalog catalog = mock(ModelCatalog.class);
        ModelCredentialProvider provider = mock(ModelCredentialProvider.class);
        when(jdbcTemplate.query(eq("SELECT selected_model_id FROM model_settings WHERE id = 1"),
                org.mockito.ArgumentMatchers.<ResultSetExtractor<String>>any())).thenReturn("gpt-6-luna");
        when(catalog.models()).thenReturn(List.of(new ModelDefinition("gpt-6-luna", "OpenAI", "test-model",
                "https://example.test", "OPENAI_API_KEY", true)));
        when(provider.resolve("OPENAI_API_KEY")).thenReturn(Optional.of("sk-secret-suffix"));
        ModelSettingsService service = new ModelSettingsService(jdbcTemplate, catalog, provider);

        ModelSettingsService.ModelOption option = service.getSettings().models().getFirst();

        assertTrue(option.apiKeyPresent());
        assertEquals("••••ffix", option.apiKeyPreview());
        org.junit.jupiter.api.Assertions.assertFalse(option.apiKeyPreview().contains("sk-secret"));
    }

    @Test
    void nonSuperAdminCannotSaveOrClearCredentialThroughService() {
        ModelCatalog catalog = mock(ModelCatalog.class);
        ModelCredentialProvider provider = mock(ModelCredentialProvider.class);
        ModelSettingsService service = new ModelSettingsService(mock(JdbcTemplate.class), catalog, provider);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                "controller", "unused", List.of(new SimpleGrantedAuthority("ROLE_EXAM_CONTROLLER")));

        assertThrows(AccessDeniedException.class,
                () -> service.saveCredential("gpt-6-luna", "test-key", authentication));
        assertThrows(AccessDeniedException.class,
                () -> service.clearCredential("gpt-6-luna", authentication));

        verifyNoInteractions(catalog, provider);
    }

    @Test
    void superAdminCredentialSaveTrimsInputAndNeverReturnsIt() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ModelCatalog catalog = mock(ModelCatalog.class);
        ModelCredentialProvider provider = mock(ModelCredentialProvider.class);
        when(jdbcTemplate.query(anyString(), org.mockito.ArgumentMatchers.<ResultSetExtractor<String>>any()))
                .thenReturn(null);
        when(catalog.models()).thenReturn(List.of(new ModelDefinition("gpt-6-luna", "OpenAI", "test-model",
                "https://example.test", "OPENAI_API_KEY", true)));
        when(catalog.find("gpt-6-luna")).thenReturn(new ModelDefinition("gpt-6-luna", "OpenAI", "test-model",
                "https://example.test", "OPENAI_API_KEY", true));
        when(provider.resolve("OPENAI_API_KEY")).thenReturn(Optional.of("sk-secret-suffix"));
        ModelSettingsService service = new ModelSettingsService(jdbcTemplate, catalog, provider);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                "admin", "unused", List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")));

        ModelSettingsService.SettingsView response = service.saveCredential("gpt-6-luna", "  test-key  ",
                authentication);

        verify(provider).save("OPENAI_API_KEY", "test-key");
        assertEquals("••••ffix", response.models().getFirst().apiKeyPreview());
    }
}
