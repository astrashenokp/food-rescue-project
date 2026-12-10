package com.example.foodrescue.analysis;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Аналіз фото", description = "Історія AI-аналізу фото продуктів")
@RestController
@RequestMapping("/api/v1/analyses")
public class AnalysisUploadController {

    private final FoodPhotoAnalysisService analysisService;
    private final AnalysisUploadValidator uploadValidator;

    public AnalysisUploadController(FoodPhotoAnalysisService analysisService,
                                    AnalysisUploadValidator uploadValidator) {
        this.analysisService = analysisService;
        this.uploadValidator = uploadValidator;
    }

    @Operation(summary = "Завантажити фото і запустити AI-аналіз")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AnalysisResponse upload(@RequestParam("file") MultipartFile file) {
        uploadValidator.validate(file);
        return analysisService.analyze(file.getOriginalFilename(), file.getContentType(), file.getResource());
    }
}
