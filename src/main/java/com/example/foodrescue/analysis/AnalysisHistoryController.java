package com.example.foodrescue.analysis;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Аналіз фото", description = "Історія AI-аналізу фото продуктів")
@RestController
@RequestMapping("/api/v1/analyses")
public class AnalysisHistoryController {

    private final FoodPhotoAnalysisService analysisService;

    public AnalysisHistoryController(FoodPhotoAnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @Operation(summary = "Історія аналізів фото поточного користувача")
    @GetMapping
    public PagedModel<AnalysisResponse> history(@RequestParam(name = "fallback", required = false) Boolean fallback,
                                                @ParameterObject @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(analysisService.history(fallback, pageable).map(AnalysisResponse::from));
    }
}
