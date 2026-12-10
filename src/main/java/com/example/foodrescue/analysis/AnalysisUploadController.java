package com.example.foodrescue.analysis;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

@Tag(name = "Аналіз фото", description = "Історія AI-аналізу фото продуктів")
@RestController
@RequestMapping("/api/v1/analyses")
public class AnalysisUploadController {

    private static final int MAX_FILE_NAME_LENGTH = 255;
    private static final Set<String> ALLOWED_TYPES = Set.of(MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE);

    private final FoodPhotoAnalysisService analysisService;

    public AnalysisUploadController(FoodPhotoAnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @Operation(summary = "Завантажити фото і запустити AI-аналіз")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AnalysisResponse upload(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidImageException("Файл порожній");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new InvalidImageException("Дозволені формати зображення: image/jpeg, image/png");
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || fileName.length() > MAX_FILE_NAME_LENGTH) {
            throw new InvalidImageException("Назва файлу відсутня або довша за 255 символів");
        }
        return AnalysisResponse.from(analysisService.analyze(fileName, contentType, file.getResource()));
    }
}
