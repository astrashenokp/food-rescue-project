package com.example.foodrescue.analysis;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisUploadValidatorTest {

    @Test
    void acceptsFileExactlyAtConfiguredLimit() {
        AnalysisUploadValidator validator = new AnalysisUploadValidator("2KB");
        assertEquals(2048L, validator.maxBytes());
        MockMultipartFile file = image(2048);

        assertDoesNotThrow(() -> validator.validate(file));
    }

    @Test
    void rejectsFileOneByteAboveConfiguredLimit() {
        AnalysisUploadValidator validator = new AnalysisUploadValidator("2KB");
        MockMultipartFile file = image(2049);

        assertThrows(MaxUploadSizeExceededException.class, () -> validator.validate(file));
    }

    private MockMultipartFile image(int size) {
        return new MockMultipartFile("file", "food.jpg", MediaType.IMAGE_JPEG_VALUE, new byte[size]);
    }
}
