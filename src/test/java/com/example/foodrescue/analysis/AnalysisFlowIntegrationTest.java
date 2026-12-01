package com.example.foodrescue.analysis;

import com.example.foodrescue.AnalysisTestSupport;
import com.example.foodrescue.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@WithMockUser(roles = "DONOR")
class AnalysisFlowIntegrationTest extends AnalysisTestSupport {

    private static final String FILE_NAME = "croissant.jpg";
    private static final String CONTENT_TYPE = "image/jpeg";
    private static final byte[] IMAGE = {1, 2, 3};
    private static final FoodPhotoAnalysis EXPECTED_RESULT =
            new FoodPhotoAnalysis("BAKERY", "GOOD", "Свіжий круасан");
    private static final FoodPhotoAnalysis EXPECTED_FALLBACK = new FoodPhotoAnalysis(
            "UNCLASSIFIED", "UNKNOWN", "Автоматичний аналіз недоступний, потрібна перевірка людиною");

    @Test
    void upload_WhenModelAnswers_ShouldPersistAnalysis() throws Exception {
        upload(FILE_NAME, CONTENT_TYPE, IMAGE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fileName").value(FILE_NAME))
                .andExpect(jsonPath("$.contentType").value(CONTENT_TYPE))
                .andExpect(jsonPath("$.result.category").value(EXPECTED_RESULT.category()))
                .andExpect(jsonPath("$.result.condition").value(EXPECTED_RESULT.condition()))
                .andExpect(jsonPath("$.result.summary").value(EXPECTED_RESULT.summary()))
                .andExpect(jsonPath("$.fallback").value(false))
                .andExpect(jsonPath("$.processingTimeMs").isNumber())
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertThat(repository.findAll()).singleElement().satisfies(history -> {
            assertThat(history.getId()).isNotNull();
            assertThat(history.getFileName()).isEqualTo(FILE_NAME);
            assertThat(history.getContentType()).isEqualTo(CONTENT_TYPE);
            assertThat(history.getResult()).isEqualTo(EXPECTED_RESULT);
            assertThat(history.isFallback()).isFalse();
            assertThat(history.getProcessingTimeMs()).isNotNegative();
            assertThat(history.getCreatedAt()).isNotNull();
        });
    }

    @Test
    void upload_WhenModelFails_ShouldPersistFallback() throws Exception {
        chatModel.fail(new IllegalStateException("Model unavailable"));

        assertFallbackSaved();
    }

    @Test
    void upload_WhenModelReturnsNotJson_ShouldPersistFallback() throws Exception {
        chatModel.reply("not JSON");

        assertFallbackSaved();
    }

    private void assertFallbackSaved() throws Exception {
        upload(FILE_NAME, CONTENT_TYPE, IMAGE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fallback").value(true))
                .andExpect(jsonPath("$.result.category").value("UNCLASSIFIED"))
                .andExpect(jsonPath("$.result.condition").value("UNKNOWN"))
                .andExpect(jsonPath("$.result.summary").value(EXPECTED_FALLBACK.summary()));

        assertThat(repository.findAll()).singleElement().satisfies(history -> {
            assertThat(history.getFileName()).isEqualTo(FILE_NAME);
            assertThat(history.getContentType()).isEqualTo(CONTENT_TYPE);
            assertThat(history.isFallback()).isTrue();
            assertThat(history.getResult()).isEqualTo(EXPECTED_FALLBACK);
            assertThat(history.getProcessingTimeMs()).isNotNegative();
            assertThat(history.getCreatedAt()).isNotNull();
        });
    }
}
