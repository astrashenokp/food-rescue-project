package com.example.foodrescue.common;

import com.example.foodrescue.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OpenApiDocumentationIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    private String document;

    @BeforeEach
    void loadDocument() throws Exception {
        document = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void everyOperationHasATagAndASummary() {
        List<Map<String, Object>> operations = JsonPath.read(document, "$.paths.*.*");

        assertThat(operations).hasSizeGreaterThan(50);
        assertThat(operations).allSatisfy(operation -> {
            assertThat(operation.get("summary")).asString().isNotBlank();
            assertThat((List<?>) operation.get("tags")).isNotEmpty();
        });
    }

    @Test
    void everyOperationDocumentsTheStandardErrorResponses() {
        List<Map<String, Object>> responses = JsonPath.read(document, "$.paths.*.*.responses");

        assertThat(responses).allSatisfy(response ->
                assertThat(response).containsKeys("400", "401", "403", "500"));
    }

    @Test
    void tagsAreGroupedByBusinessArea() {
        List<String> tags = JsonPath.read(document, "$.paths.*.*.tags[*]");

        assertThat(tags).contains("Лоти", "Доставка", "Волонтери", "Організації", "Сповіщення", "Звіти");
    }
}
