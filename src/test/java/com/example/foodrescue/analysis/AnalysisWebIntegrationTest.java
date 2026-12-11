package com.example.foodrescue.analysis;

import com.example.foodrescue.AnalysisTestSupport;
import com.example.foodrescue.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
@WithMockUser(roles = "DONOR")
class AnalysisWebIntegrationTest extends AnalysisTestSupport {

    private static final String WEB_URL = "/analyses";
    private static final String FILE_NAME = "bread.jpg";
    private static final byte[] IMAGE = {1, 2, 3};

    @Test
    void pageShowsUploadForm() throws Exception {
        mvc.perform(get(WEB_URL))
                .andExpect(status().isOk())
                .andExpect(view().name("analysis/index"))
                .andExpect(content().string(containsString("multipart/form-data")))
                .andExpect(content().string(containsString("Проаналізувати фото")));
    }

    @Test
    void uploadShowsResultAndHistory() throws Exception {
        var response = mvc.perform(multipart(WEB_URL).file(image()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(WEB_URL))
                .andExpect(flash().attributeExists("analysisResult"))
                .andReturn();
        mvc.perform(get(WEB_URL).flashAttrs(response.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Аналіз фото виконано моделлю")))
                .andExpect(content().string(containsString("Випічка")))
                .andExpect(content().string(containsString(FILE_NAME)));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void uploadWithUnavailableModelShowsFallback() throws Exception {
        chatModel.fail(new IllegalStateException("Model unavailable"));
        var response = mvc.perform(multipart(WEB_URL).file(image()).with(csrf()))
                .andExpect(redirectedUrl(WEB_URL))
                .andReturn();
        mvc.perform(get(WEB_URL).flashAttrs(response.getFlashMap()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Потрібна перевірка людиною")))
                .andExpect(content().string(containsString("Резервний результат")));
        assertThat(repository.findAll()).singleElement().satisfies(entry -> assertThat(entry.isFallback()).isTrue());
    }

    @Test
    void invalidFileShowsErrorWithoutSaving() throws Exception {
        var file = new MockMultipartFile("file", "note.txt", MediaType.TEXT_PLAIN_VALUE, IMAGE);
        mvc.perform(multipart(WEB_URL).file(file).with(csrf()))
                .andExpect(redirectedUrl(WEB_URL))
                .andExpect(flash().attribute("errorMessage", "Дозволені формати зображення: image/jpeg, image/png"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void oversizedFileShowsHtml413WithoutSaving() throws Exception {
        var file = new MockMultipartFile("file", FILE_NAME, MediaType.IMAGE_JPEG_VALUE,
                new byte[5 * 1024 * 1024 + 1]);
        mvc.perform(multipart(WEB_URL).file(file).with(csrf()))
                .andExpect(status().is(413))
                .andExpect(view().name("error/413"))
                .andExpect(content().string(containsString("Розмір завантаження перевищує дозволений ліміт")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void missingFileShowsErrorWithoutSaving() throws Exception {
        mvc.perform(multipart(WEB_URL).with(csrf()))
                .andExpect(redirectedUrl(WEB_URL))
                .andExpect(flash().attribute("errorMessage", "Файл порожній"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void uploadWithoutCsrfIsForbidden() throws Exception {
        mvc.perform(multipart(WEB_URL).file(image())).andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @Test
    @WithAnonymousUser
    void anonymousCannotAccessPage() throws Exception {
        mvc.perform(get(WEB_URL)).andExpect(status().is3xxRedirection());
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("file", FILE_NAME, MediaType.IMAGE_JPEG_VALUE, IMAGE);
    }
}
