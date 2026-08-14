package com.skala.record.service;

import com.skala.record.dto.MealAnalysisRequest;
import com.skala.record.dto.MealAnalysisPreparation;
import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.config.OpenAiProperties;
import com.skala.record.entity.MealAnalysis;
import com.skala.record.repository.MealAnalysisRepository;
import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.OptimizedImage;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MealAnalysisStateService {

    private final MealAnalysisRepository repository;
    private final OpenAiProperties openAiProperties;

    public MealAnalysisStateService(
            MealAnalysisRepository repository,
            OpenAiProperties openAiProperties
    ) {
        this.repository = repository;
        this.openAiProperties = openAiProperties;
    }

    @Transactional(readOnly = true)
    public Optional<MealAnalysis> findByRequest(
            String userId,
            UUID requestId
    ) {
        return repository.findByUserIdAndRequestId(userId, requestId);
    }

    @Transactional
    public MealAnalysisPreparation prepare(
            String userId,
            UUID requestId,
            MealAnalysisRequest request
    ) {
        Optional<MealAnalysis> existing = repository.findByUserIdAndRequestId(
                userId,
                requestId
        );
        if (existing.isPresent()) {
            MealAnalysis analysis = existing.get();
            if (isFinished(analysis.getStatus())) {
                return new MealAnalysisPreparation(analysis, false);
            }
            if (analysis.getStatus() == MealAnalysisStatus.REQUESTED
                    || analysis.getStatus() == MealAnalysisStatus.PROCESSING) {
                throw inProgress();
            }
            analysis.restart(
                    request.mealType(),
                    request.eatenAt(),
                    request.goal(),
                    normalizeMemo(request.memo()),
                    openAiProperties.model(),
                    openAiProperties.promptVersion()
            );
            return new MealAnalysisPreparation(repository.save(analysis), true);
        }

        MealAnalysis analysis = MealAnalysis.requested(
                requestId,
                userId,
                request.mealType(),
                request.eatenAt(),
                request.goal(),
                normalizeMemo(request.memo()),
                openAiProperties.model(),
                openAiProperties.promptVersion()
        );
        return new MealAnalysisPreparation(repository.save(analysis), true);
    }

    @Transactional
    public void markProcessing(UUID analysisId) {
        findRequired(analysisId).markProcessing();
    }

    @Transactional
    public MealAnalysis complete(
            UUID analysisId,
            MealAnalysisStatus status,
            OptimizedImage image,
            String objectKey,
            String resultJson,
            MealVisionAnalysis visionAnalysis,
            Double caloriesMin,
            Double caloriesMax,
            Integer balanceScore,
            Double confidence
    ) {
        MealAnalysis analysis = findRequired(analysisId);
        analysis.complete(
                status,
                image,
                objectKey,
                resultJson,
                visionAnalysis,
                caloriesMin,
                caloriesMax,
                balanceScore,
                confidence
        );
        return analysis;
    }

    @Transactional
    public void fail(UUID analysisId, String code, String safeMessage) {
        repository.findById(analysisId)
                .ifPresent(analysis -> analysis.fail(code, safeMessage));
    }

    @Transactional(readOnly = true)
    public MealAnalysis getOwned(UUID analysisId, String userId) {
        return repository.findByIdAndUserId(analysisId, userId)
                .orElseThrow(() -> new MealAnalysisException(
                        HttpStatus.NOT_FOUND,
                        "MEAL_ANALYSIS_NOT_FOUND",
                        "식단 분석 결과를 찾을 수 없습니다."
                ));
    }

    @Transactional(readOnly = true)
    public List<MealAnalysis> findHistory(String userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return repository
                .findByUserIdAndStatusInOrderByEatenAtDescCreatedAtDesc(
                        userId,
                        List.of(
                                MealAnalysisStatus.COMPLETED,
                                MealAnalysisStatus.NEEDS_RETAKE,
                                MealAnalysisStatus.REVIEW_REQUIRED
                        ),
                        PageRequest.of(0, safeLimit)
                );
    }

    private MealAnalysis findRequired(UUID analysisId) {
        return repository.findById(analysisId)
                .orElseThrow(() -> new IllegalStateException(
                        "Meal analysis disappeared: " + analysisId
                ));
    }

    private boolean isFinished(MealAnalysisStatus status) {
        return status == MealAnalysisStatus.COMPLETED
                || status == MealAnalysisStatus.NEEDS_RETAKE
                || status == MealAnalysisStatus.REVIEW_REQUIRED;
    }

    private String normalizeMemo(String memo) {
        return memo == null || memo.isBlank() ? null : memo.strip();
    }

    private MealAnalysisException inProgress() {
        return new MealAnalysisException(
                HttpStatus.CONFLICT,
                "ANALYSIS_IN_PROGRESS",
                "동일한 요청의 식단 분석이 이미 진행 중입니다."
        );
    }
}
