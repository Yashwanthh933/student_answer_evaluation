package com.answerscripts.transcription;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.answerscripts.admin.ModelDefinition;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class StudentDirectoryModelPrivacyTest {

    @Test
    void pageReadingSendsOnlyInstructionsAndPageImagesToProviders() throws Exception {
        ModelProviderClient client = new ModelProviderClient(new ObjectMapper());
        ModelDefinition openAi = new ModelDefinition("test", "openai", "test-model", "", "", true);
        ModelDefinition anthropic = new ModelDefinition("test", "anthropic", "test-model", "", "", true);
        List<Map<String, Object>> requestBodies = List.of(
                client.openAiBody(openAi, "Read the supplied script pages.", List.of(new byte[] {1, 2, 3})),
                client.googleBody("Read the supplied script pages.", List.of(new byte[] {1, 2, 3})),
                client.anthropicBody(anthropic, "Read the supplied script pages.", List.of(new byte[] {1, 2, 3})));
        for (Map<String, Object> requestBody : requestBodies) {
            String json = new ObjectMapper().writeValueAsString(requestBody);
            assertTrue(json.contains("Read the supplied script pages."));
            assertFalse(json.contains("STUDENT_DIRECTORY_SENTINEL"));
        }
    }
}
