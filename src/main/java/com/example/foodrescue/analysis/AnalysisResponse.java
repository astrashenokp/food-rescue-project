package com.example.foodrescue.analysis;

import java.time.Instant;

public record AnalysisResponse(Long id, String fileName, String contentType, FoodPhotoAnalysis result,
                               boolean fallback, long processingTimeMs, Instant createdAt) {

    static AnalysisResponse from(AnalysisHistory history) {
        return new AnalysisResponse(history.getId(), history.getFileName(), history.getContentType(),
                history.getResult(), history.isFallback(), history.getProcessingTimeMs(), history.getCreatedAt());
    }
}
