package com.skala.record.service;

import com.skala.record.dto.OptimizedImage;
import com.skala.record.dto.StoredMealImage;

import java.util.UUID;

public interface MealImageStorage {
    String save(UUID analysisId, OptimizedImage image);

    StoredMealImage load(String objectKey);

    void delete(String objectKey);
}
