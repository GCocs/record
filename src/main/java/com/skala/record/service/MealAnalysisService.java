package com.skala.record.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skala.record.dto.MealAnalysisContext;
import com.skala.record.dto.MealAnalysisHistoryResponse;
import com.skala.record.dto.MealAnalysisOperation;
import com.skala.record.dto.MealAnalysisPreparation;
import com.skala.record.dto.MealAnalysisRequest;
import com.skala.record.dto.MealAnalysisResponse;
import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.config.MealAnalysisProperties;
import com.skala.record.entity.MealAnalysis;
import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.dto.MealAiAnalysisResult;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.OptimizedImage;
import com.skala.record.dto.StoredMealImage;
import com.skala.record.dto.ValidatedMealAnalysis;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MealAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(
            MealAnalysisService.class
    );

    public static final String DISCLAIMER =
            "사진을 바탕으로 한 추정치이며 의료적 진단이나 정확한 영양 측정을 대신하지 않습니다.";

    private final ImageOptimizationService imageOptimizationService;
    private final MealVisionAnalyzer mealVisionAnalyzer;
    private final MealAnalysisResultValidator resultValidator;
    private final MealImageStorage imageStorage;
    private final MealAnalysisStateService stateService;
    private final MealAnalysisProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MealAnalysisService(
            ImageOptimizationService imageOptimizationService,
            MealVisionAnalyzer mealVisionAnalyzer,
            MealAnalysisResultValidator resultValidator,
            MealImageStorage imageStorage,
            MealAnalysisStateService stateService,
            MealAnalysisProperties properties
    ) {
        this.imageOptimizationService = imageOptimizationService;
        this.mealVisionAnalyzer = mealVisionAnalyzer;
        this.resultValidator = resultValidator;
        this.imageStorage = imageStorage;
        this.stateService = stateService;
        this.properties = properties;
    }

    public MealAnalysisOperation analyze(
            UUID requestId,
            MultipartFile image,
            MealAnalysisRequest request
    ) {
        String userId = currentUserId();
        Optional<MealAnalysis> duplicate = stateService.findByRequest(
                userId,
                requestId
        );
        if (duplicate.isPresent()
                && isFinished(duplicate.get().getStatus())) {
            return new MealAnalysisOperation(
                    toResponse(duplicate.get()),
                    false
            );
        }

        OptimizedImage optimizedImage = imageOptimizationService
                .validateAndOptimize(image);
        MealAnalysisPreparation preparation = stateService.prepare(
                userId,
                requestId,
                request
        );
        if (!preparation.shouldProcess()) {
            return new MealAnalysisOperation(
                    toResponse(preparation.analysis()),
                    false
            );
        }

        UUID analysisId = preparation.analysis().getId();
        String objectKey = null;
        try {
            stateService.markProcessing(analysisId);
            MealVisionAnalysis visionAnalysis = mealVisionAnalyzer.analyze(
                    optimizedImage,
                    new MealAnalysisContext(
                            request.mealType(),
                            request.eatenAt(),
                            request.goal(),
                            request.memo(),
                            safetyIdentifier(userId)
                    )
            );
            ValidatedMealAnalysis validated = resultValidator.validate(
                    visionAnalysis.result()
            );
            objectKey = imageStorage.save(analysisId, optimizedImage);
            String resultJson = serialize(validated.result());

            MealAnalysis completed = stateService.complete(
                    analysisId,
                    validated.status(),
                    optimizedImage,
                    objectKey,
                    resultJson,
                    visionAnalysis,
                    caloriesMin(validated),
                    caloriesMax(validated),
                    balanceScore(validated),
                    validated.result().overallConfidence
            );
            log.info(
                    "Meal analysis completed requestId={} analysisId={} status={} image={}x{} bytes={} latencyMs={} inputTokens={} outputTokens={}",
                    requestId,
                    analysisId,
                    validated.status(),
                    optimizedImage.width(),
                    optimizedImage.height(),
                    optimizedImage.sizeBytes(),
                    visionAnalysis.latencyMs(),
                    visionAnalysis.inputTokens(),
                    visionAnalysis.outputTokens()
            );
            return new MealAnalysisOperation(
                    toResponse(completed, validated.message()),
                    true
            );
        } catch (MealAnalysisException exception) {
            if (objectKey != null) {
                imageStorage.delete(objectKey);
            }
            stateService.fail(analysisId, exception.code(), exception.getMessage());
            log.warn(
                    "Meal analysis failed requestId={} analysisId={} errorCode={}",
                    requestId,
                    analysisId,
                    exception.code()
            );
            throw exception;
        } catch (RuntimeException exception) {
            if (objectKey != null) {
                imageStorage.delete(objectKey);
            }
            String message = "식단 분석을 완료하지 못했습니다.";
            stateService.fail(analysisId, "MEAL_ANALYSIS_FAILED", message);
            throw new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "MEAL_ANALYSIS_FAILED",
                    message,
                    exception
            );
        }
    }

    public MealAnalysisResponse get(UUID analysisId) {
        return toResponse(stateService.getOwned(
                analysisId,
                currentUserId()
        ));
    }

    public List<MealAnalysisHistoryResponse> getHistory(int limit) {
        return stateService.findHistory(currentUserId(), limit).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    public StoredMealImage getImage(UUID analysisId) {
        MealAnalysis analysis = stateService.getOwned(
                analysisId,
                currentUserId()
        );
        if (analysis.getImageObjectKey() == null) {
            throw new MealAnalysisException(
                    HttpStatus.NOT_FOUND,
                    "MEAL_IMAGE_NOT_FOUND",
                    "분석 이미지를 찾을 수 없습니다."
            );
        }
        return imageStorage.load(analysis.getImageObjectKey());
    }

    private MealAnalysisResponse toResponse(MealAnalysis analysis) {
        return toResponse(analysis, null);
    }

    private MealAnalysisHistoryResponse toHistoryResponse(
            MealAnalysis analysis
    ) {
        return new MealAnalysisHistoryResponse(
                analysis.getId(),
                analysis.getStatus(),
                analysis.getMealType(),
                analysis.getEatenAt(),
                imageUrl(analysis),
                analysis.getTotalCaloriesMin(),
                analysis.getTotalCaloriesMax(),
                analysis.getBalanceScore(),
                analysis.getOverallConfidence(),
                analysis.getCreatedAt()
        );
    }

    private MealAnalysisResponse toResponse(
            MealAnalysis analysis,
            String message
    ) {
        MealAiAnalysisResult result = deserialize(analysis.getResultJson());
        String resolvedMessage = message;
        if (resolvedMessage == null
                && analysis.getStatus() == MealAnalysisStatus.NEEDS_RETAKE
                && result != null
                && result.imageQuality != null) {
            resolvedMessage = result.imageQuality.retakeGuide;
        }
        if (resolvedMessage == null
                && analysis.getStatus() == MealAnalysisStatus.REVIEW_REQUIRED) {
            resolvedMessage = "분석값의 일관성을 자동으로 확인하지 못했습니다. 사진과 입력 내용을 확인해 주세요.";
        }

        return new MealAnalysisResponse(
                analysis.getId(),
                analysis.getStatus(),
                analysis.getMealType(),
                analysis.getEatenAt(),
                imageUrl(analysis),
                result == null ? null : result.imageQuality,
                result == null ? null : result.foods,
                result == null ? null : result.totalNutrition,
                result == null ? null : result.evaluation,
                result == null ? null : result.overallConfidence,
                result == null ? null : result.needsUserConfirmation,
                result == null ? null : result.confirmationQuestions,
                result == null ? null : result.globalUncertainties,
                resolvedMessage,
                DISCLAIMER
        );
    }

    private String imageUrl(MealAnalysis analysis) {
        return analysis.getImageObjectKey() == null
                ? null
                : "/api/v1/meal-analyses/" + analysis.getId() + "/image";
    }

    private String serialize(MealAiAnalysisResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException exception) {
            throw new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "ANALYSIS_SERIALIZATION_FAILED",
                    "분석 결과를 저장하지 못했습니다.",
                    exception
            );
        }
    }

    private MealAiAnalysisResult deserialize(String resultJson) {
        if (resultJson == null || resultJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(
                    resultJson,
                    MealAiAnalysisResult.class
            );
        } catch (JsonProcessingException exception) {
            throw new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "ANALYSIS_RESULT_UNAVAILABLE",
                    "저장된 분석 결과를 불러오지 못했습니다.",
                    exception
            );
        }
    }

    private Double caloriesMin(ValidatedMealAnalysis validated) {
        return validated.result().totalNutrition == null
                ? null
                : validated.result().totalNutrition.caloriesKcal.min;
    }

    private Double caloriesMax(ValidatedMealAnalysis validated) {
        return validated.result().totalNutrition == null
                ? null
                : validated.result().totalNutrition.caloriesKcal.max;
    }

    private Integer balanceScore(ValidatedMealAnalysis validated) {
        return validated.result().evaluation == null
                ? null
                : validated.result().evaluation.balanceScore;
    }

    private boolean isFinished(MealAnalysisStatus status) {
        return status == MealAnalysisStatus.COMPLETED
                || status == MealAnalysisStatus.NEEDS_RETAKE
                || status == MealAnalysisStatus.REVIEW_REQUIRED;
    }

    private String currentUserId() {
        String localUserId = properties.localUserId();
        if (localUserId == null || localUserId.isBlank()) {
            return "local-user";
        }
        return localUserId;
    }

    private String safetyIdentifier(String userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    userId.getBytes(StandardCharsets.UTF_8)
            );
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
