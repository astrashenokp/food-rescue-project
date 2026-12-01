package com.example.foodrescue.analysis;

import com.example.foodrescue.AnalysisTestSupport;
import com.example.foodrescue.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@WithMockUser(roles = "DONOR")
class AnalysisHistoryIntegrationTest extends AnalysisTestSupport {

    private static final FoodPhotoAnalysis RESULT = new FoodPhotoAnalysis("BAKERY", "GOOD", "Свіжий круасан");
    private static final FoodPhotoAnalysis FALLBACK = new FoodPhotoAnalysis(
            "UNCLASSIFIED", "UNKNOWN", "Автоматичний аналіз недоступний, потрібна перевірка людиною");
    private static final Instant START = Instant.parse("2026-11-25T12:00:00Z");

    @Test
    void history_WhenPaged_ShouldReturnRequestedPageNewestFirst() throws Exception {
        saveAnalysis("first.jpg", false, START);
        saveAnalysis("second.jpg", false, START.plusSeconds(1));
        saveAnalysis("third.jpg", false, START.plusSeconds(2));
        saveAnalysis("fourth.jpg", false, START.plusSeconds(3));

        mvc.perform(get(URL).param("size", "2").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].fileName").value("fourth.jpg"))
                .andExpect(jsonPath("$.content[1].fileName").value("third.jpg"))
                .andExpect(jsonPath("$.page.number").value(0));

        mvc.perform(get(URL).param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].fileName").value("second.jpg"))
                .andExpect(jsonPath("$.content[1].fileName").value("first.jpg"))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.number").value(1))
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.page.totalPages").value(2));
    }

    @Test
    void history_WhenFilteredByFallback_ShouldReturnMatchingAnalyses() throws Exception {
        saveAnalysis("success.jpg", false, START);
        saveAnalysis("fallback.jpg", true, START.plusSeconds(1));

        mvc.perform(get(URL).param("fallback", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].fileName").value("fallback.jpg"))
                .andExpect(jsonPath("$.content[0].fallback").value(true))
                .andExpect(jsonPath("$.content[0].result.category").value("UNCLASSIFIED"))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        mvc.perform(get(URL).param("fallback", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].fileName").value("success.jpg"))
                .andExpect(jsonPath("$.content[0].fallback").value(false))
                .andExpect(jsonPath("$.content[0].result.category").value("BAKERY"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    @WithAnonymousUser
    void history_WhenAnonymous_ShouldReturnUnauthorized() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().isUnauthorized());
    }

    private void saveAnalysis(String fileName, boolean fallback, Instant createdAt) {
        FoodPhotoAnalysis result = fallback ? FALLBACK : RESULT;
        repository.save(new AnalysisHistory(fileName, "image/jpeg", result, fallback, 10, createdAt));
    }
}
