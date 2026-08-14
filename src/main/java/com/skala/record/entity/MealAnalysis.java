package com.skala.record.entity;

import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.dto.OptimizedImage;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "meal_analysis",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_meal_analysis_user_request",
                columnNames = {"user_id", "request_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MealAnalysis {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "meal_type", nullable = false, length = 20)
    private MealType mealType;

    @Column(name = "eaten_at", nullable = false)
    private OffsetDateTime eatenAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private MealAnalysisStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "goal_snapshot", nullable = false, length = 30)
    private DietGoal goalSnapshot;

    @Column(name = "user_memo", length = 500)
    private String userMemo;

    @Column(name = "image_object_key", length = 500)
    private String imageObjectKey;

    @Column(name = "image_sha256", length = 64)
    private String imageSha256;

    @Column(name = "image_width")
    private Integer imageWidth;

    @Column(name = "image_height")
    private Integer imageHeight;

    @Column(name = "image_size_bytes")
    private Long imageSizeBytes;

    @Column(name = "model_name", length = 100)
    private String modelName;

    @Column(name = "prompt_version", length = 100)
    private String promptVersion;

    @Column(name = "provider_response_id", length = 200)
    private String providerResponseId;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "total_calories_min")
    private Double totalCaloriesMin;

    @Column(name = "total_calories_max")
    private Double totalCaloriesMax;

    @Column(name = "balance_score")
    private Integer balanceScore;

    @Column(name = "overall_confidence")
    private Double overallConfidence;

    @Column(name = "input_tokens")
    private Long inputTokens;

    @Column(name = "output_tokens")
    private Long outputTokens;

    @Column(name = "cached_input_tokens")
    private Long cachedInputTokens;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(name = "error_message_safe", length = 500)
    private String errorMessageSafe;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static MealAnalysis requested(
            UUID requestId,
            String userId,
            MealType mealType,
            OffsetDateTime eatenAt,
            DietGoal goal,
            String memo,
            String modelName,
            String promptVersion
    ) {
        MealAnalysis analysis = new MealAnalysis();
        analysis.id = UUID.randomUUID();
        analysis.requestId = requestId;
        analysis.userId = userId;
        analysis.restart(
                mealType,
                eatenAt,
                goal,
                memo,
                modelName,
                promptVersion
        );
        analysis.createdAt = OffsetDateTime.now();
        return analysis;
    }

    public void restart(
            MealType mealType,
            OffsetDateTime eatenAt,
            DietGoal goal,
            String memo,
            String modelName,
            String promptVersion
    ) {
        this.mealType = mealType;
        this.eatenAt = eatenAt;
        this.goalSnapshot = goal;
        this.userMemo = memo;
        this.modelName = modelName;
        this.promptVersion = promptVersion;
        this.status = MealAnalysisStatus.REQUESTED;
        this.errorCode = null;
        this.errorMessageSafe = null;
        this.updatedAt = OffsetDateTime.now();
    }

    public void markProcessing() {
        this.status = MealAnalysisStatus.PROCESSING;
        this.updatedAt = OffsetDateTime.now();
    }

    public void complete(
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
        this.status = status;
        this.imageObjectKey = objectKey;
        this.imageSha256 = image.sha256();
        this.imageWidth = image.width();
        this.imageHeight = image.height();
        this.imageSizeBytes = image.sizeBytes();
        this.resultJson = resultJson;
        this.providerResponseId = visionAnalysis.providerResponseId();
        this.totalCaloriesMin = caloriesMin;
        this.totalCaloriesMax = caloriesMax;
        this.balanceScore = balanceScore;
        this.overallConfidence = confidence;
        this.inputTokens = visionAnalysis.inputTokens();
        this.outputTokens = visionAnalysis.outputTokens();
        this.cachedInputTokens = visionAnalysis.cachedInputTokens();
        this.latencyMs = visionAnalysis.latencyMs();
        this.errorCode = null;
        this.errorMessageSafe = null;
        this.updatedAt = OffsetDateTime.now();
    }

    public void fail(String code, String safeMessage) {
        this.status = MealAnalysisStatus.FAILED;
        this.errorCode = code;
        this.errorMessageSafe = safeMessage;
        this.updatedAt = OffsetDateTime.now();
    }
}
