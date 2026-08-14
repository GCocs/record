package com.skala.record.repository;

import com.skala.record.entity.MealAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MealAnalysisRepository
        extends JpaRepository<MealAnalysis, UUID> {

    Optional<MealAnalysis> findByUserIdAndRequestId(
            String userId,
            UUID requestId
    );

    Optional<MealAnalysis> findByIdAndUserId(UUID id, String userId);
}
