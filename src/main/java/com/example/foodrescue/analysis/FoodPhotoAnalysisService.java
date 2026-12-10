package com.example.foodrescue.analysis;

import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface FoodPhotoAnalysisService {

    AnalysisResponse analyze(String fileName, String contentType, Resource image);

    Page<AnalysisResponse> history(Boolean fallback, Pageable pageable);
}
