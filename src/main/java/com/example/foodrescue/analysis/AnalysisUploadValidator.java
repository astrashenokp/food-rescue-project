package com.example.foodrescue.analysis;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

@Component
final class AnalysisUploadValidator {

    private static final int MAX_FILE_NAME_LENGTH = 255;
    private static final Set<String> ALLOWED_TYPES = Set.of(MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE);

    private final long maxBytes;
    private final String maxFileSize;

    AnalysisUploadValidator(@Value("${spring.servlet.multipart.max-file-size}") String maxFileSize) {
        this.maxFileSize = maxFileSize;
        this.maxBytes = DataSize.parse(maxFileSize).toBytes();
    }

    long maxBytes() {
        return maxBytes;
    }

    String maxFileSize() {
        return maxFileSize;
    }

    void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidImageException("Файл порожній");
        }
        if (maxBytes >= 0 && file.getSize() > maxBytes) {
            throw new MaxUploadSizeExceededException(maxBytes);
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new InvalidImageException("Дозволені формати зображення: image/jpeg, image/png");
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || fileName.isBlank() || fileName.length() > MAX_FILE_NAME_LENGTH) {
            throw new InvalidImageException("Назва файлу відсутня або довша за 255 символів");
        }
    }
}
