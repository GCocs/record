package com.skala.record.repository;

import com.skala.record.entity.MealAnalysis;
import com.skala.record.entity.MealAnalysisStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MealAnalysisRepository
        extends JpaRepository<MealAnalysis, UUID> {

    Optional<MealAnalysis> findByUserIdAndRequestId(
            String userId,
            UUID requestId
    );

    Optional<MealAnalysis> findByIdAndUserId(UUID id, String userId);

    List<MealAnalysis> findByUserIdAndStatusInOrderByEatenAtDescCreatedAtDesc(
            String userId,
            Collection<MealAnalysisStatus> statuses,
            Pageable pageable
    );
}
