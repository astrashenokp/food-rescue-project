package com.example.foodrescue.analysis;

import com.example.foodrescue.AnalysisTestSupport;
import com.example.foodrescue.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
@WithMockUser(roles = "DONOR")
class AnalysisUploadIntegrationTest extends AnalysisTestSupport {

    private static final String FILE_NAME = "bread.jpg";
    private static final byte[] IMAGE = {1, 2, 3};

    @Test
    void upload_WhenNotImage_ShouldRejectAndKeepHistoryEmpty() throws Exception {
        assertRejected(upload("note.txt", MediaType.TEXT_PLAIN_VALUE, IMAGE), 422,
                "Дозволені формати зображення: image/jpeg, image/png");
    }

    @Test
    void upload_WhenEmptyFile_ShouldRejectAndKeepHistoryEmpty() throws Exception {
        assertRejected(upload(FILE_NAME, MediaType.IMAGE_JPEG_VALUE, new byte[0]), 422, "Файл порожній");
    }

    @Test
    void upload_WhenFileNameTooLong_ShouldRejectAndKeepHistoryEmpty() throws Exception {
        String fileName = "a".repeat(252) + ".jpg";

        assertRejected(upload(fileName, MediaType.IMAGE_JPEG_VALUE, IMAGE), 422,
                "Назва файлу відсутня або довша за 255 символів");
    }

    @Test
    void upload_WhenFileTooLarge_ShouldReturn413WithoutSaving() throws Exception {
        assertRejected(upload(FILE_NAME, MediaType.IMAGE_JPEG_VALUE, new byte[5 * 1024 * 1024 + 1]), 413,
                "Розмір завантаження перевищує дозволений ліміт. Виберіть менший файл.");
    }

    @Test
    void upload_WhenFilePartMissing_ShouldRejectAndKeepHistoryEmpty() throws Exception {
        assertRejected(mvc.perform(multipart(URL).param("x", "1")), 400,
                "Required part 'file' is not present.");
    }

    @Test
    @WithAnonymousUser
    void upload_WhenAnonymous_ShouldRejectAndKeepHistoryEmpty() throws Exception {
        assertRejected(upload(FILE_NAME, MediaType.IMAGE_JPEG_VALUE, IMAGE), 401, "Потрібна автентифікація");
    }

    private void assertRejected(ResultActions response, int expectedStatus, String detail) throws Exception {
        response.andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.detail").value(detail));
        assertThat(repository.count()).isZero();
    }
}
