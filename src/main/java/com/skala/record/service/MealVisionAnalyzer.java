package com.skala.record.service;

import com.skala.record.dto.MealAnalysisContext;
import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.dto.OptimizedImage;

public interface MealVisionAnalyzer {
    MealVisionAnalysis analyze(
            OptimizedImage image,
            MealAnalysisContext context
    );
}
