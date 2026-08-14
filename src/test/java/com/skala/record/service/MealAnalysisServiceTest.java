package com.skala.record.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skala.record.dto.MealAnalysisRequest;
import com.skala.record.dto.MealAnalysisOperation;
import com.skala.record.dto.MealAnalysisPreparation;
import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.config.MealAnalysisProperties;
import com.skala.record.entity.DietGoal;
import com.skala.record.entity.MealAnalysis;
import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.entity.MealType;
import com.skala.record.dto.DietEvaluation;
import com.skala.record.dto.FoodItemResult;
import com.skala.record.dto.ImageQuality;
import com.skala.record.dto.MealAiAnalysisResult;
import com.skala.record.dto.NumberRange;
import com.skala.record.dto.NutritionEstimate;
import com.skala.record.dto.OptimizedImage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MealAnalysisServiceTest {

    @Mock
    private ImageOptimizationService imageOptimizationService;
    @Mock
    private MealVisionAnalyzer mealVisionAnalyzer;
    @Mock
    private MealImageStorage imageStorage;
    @Mock
    private MealAnalysisStateService stateService;

    private MealAnalysisService service;
    private MealAnalysisResultValidator validator;

    @BeforeEach
    void setUp() {
        validator = new MealAnalysisResultValidator();
        service = new MealAnalysisService(
                imageOptimizationService,
                mealVisionAnalyzer,
                validator,
                imageStorage,
                stateService,
                new MealAnalysisProperties("local-user")
        );
    }

    @Test
    void orchestratesOptimizationAnalysisStorageAndCompletion() throws Exception {
        UUID requestId = UUID.randomUUID();
        MealAnalysisRequest request = request();
        OptimizedImage image = optimizedImage();
        MealAiAnalysisResult aiResult = validResult();
        MealVisionAnalysis vision = new MealVisionAnalysis(
                aiResult,
                "resp_123",
                120,
                80,
                10,
                850
        );
        MealAnalysis analysis = MealAnalysis.requested(
                requestId,
                "local-user",
                request.mealType(),
                request.eatenAt(),
                request.goal(),
                request.memo(),
                "gpt-5.6-terra",
                "meal-analysis-v1"
        );
        String resultJson = new ObjectMapper().writeValueAsString(aiResult);
        analysis.complete(
                MealAnalysisStatus.COMPLETED,
                image,
                "meal.jpg",
                resultJson,
                vision,
                500.0,
                700.0,
                78,
                0.82
        );

        when(stateService.findByRequest("local-user", requestId))
                .thenReturn(Optional.empty());
        when(imageOptimizationService.validateAndOptimize(any()))
                .thenReturn(image);
        when(stateService.prepare("local-user", requestId, request))
                .thenReturn(new MealAnalysisPreparation(analysis, true));
        when(mealVisionAnalyzer.analyze(any(), any())).thenReturn(vision);
        when(imageStorage.save(analysis.getId(), image)).thenReturn("meal.jpg");
        when(stateService.complete(
                eq(analysis.getId()),
                eq(MealAnalysisStatus.COMPLETED),
                eq(image),
                eq("meal.jpg"),
                anyString(),
                eq(vision),
                anyDouble(),
                anyDouble(),
                anyInt(),
                anyDouble()
        )).thenReturn(analysis);

        MealAnalysisOperation operation = service.analyze(
                requestId,
                new MockMultipartFile("image", new byte[]{1}),
                request
        );

        assertThat(operation.created()).isTrue();
        assertThat(operation.response().status())
                .isEqualTo(MealAnalysisStatus.COMPLETED);
        assertThat(operation.response().foods()).hasSize(1);
        assertThat(operation.response().imageUrl())
                .contains(analysis.getId().toString());
        verify(mealVisionAnalyzer).analyze(eq(image), any());
        verify(imageStorage).save(analysis.getId(), image);
    }

    @Test
    void returnsFinishedDuplicateWithoutAnotherAiCall() throws Exception {
        UUID requestId = UUID.randomUUID();
        MealAnalysisRequest request = request();
        MealAnalysis analysis = MealAnalysis.requested(
                requestId,
                "local-user",
                request.mealType(),
                request.eatenAt(),
                request.goal(),
                request.memo(),
                "gpt-5.6-terra",
                "meal-analysis-v1"
        );
        MealAiAnalysisResult result = validResult();
        MealVisionAnalysis vision = new MealVisionAnalysis(
                result, "resp_123", 10, 10, 0, 100
        );
        analysis.complete(
                MealAnalysisStatus.COMPLETED,
                optimizedImage(),
                "meal.jpg",
                new ObjectMapper().writeValueAsString(result),
                vision,
                500.0,
                700.0,
                78,
                0.82
        );
        when(stateService.findByRequest("local-user", requestId))
                .thenReturn(Optional.of(analysis));

        MealAnalysisOperation operation = service.analyze(
                requestId,
                new MockMultipartFile("image", new byte[]{1}),
                request
        );

        assertThat(operation.created()).isFalse();
        assertThat(operation.response().analysisId()).isEqualTo(analysis.getId());
        verifyNoInteractions(imageOptimizationService, mealVisionAnalyzer, imageStorage);
        verify(stateService, never()).prepare(anyString(), any(), any());
    }

    @Test
    void returnsSavedAnalysisHistoryWithoutAnotherAiCall() throws Exception {
        MealAnalysisRequest request = request();
        MealAnalysis analysis = MealAnalysis.requested(
                UUID.randomUUID(),
                "local-user",
                request.mealType(),
                request.eatenAt(),
                request.goal(),
                request.memo(),
                "gpt-5.6-terra",
                "meal-analysis-v1"
        );
        MealVisionAnalysis vision = new MealVisionAnalysis(
                validResult(), "resp_123", 10, 10, 0, 100
        );
        analysis.complete(
                MealAnalysisStatus.COMPLETED,
                optimizedImage(),
                "meal.jpg",
                new ObjectMapper().writeValueAsString(validResult()),
                vision,
                500.0,
                700.0,
                78,
                0.82
        );
        when(stateService.findHistory("local-user", 20))
                .thenReturn(List.of(analysis));

        var history = service.getHistory(20);

        assertThat(history).hasSize(1);
        assertThat(history.getFirst().analysisId()).isEqualTo(analysis.getId());
        assertThat(history.getFirst().totalCaloriesMin()).isEqualTo(500.0);
        assertThat(history.getFirst().totalCaloriesMax()).isEqualTo(700.0);
        assertThat(history.getFirst().balanceScore()).isEqualTo(78);
        assertThat(history.getFirst().imageUrl())
                .isEqualTo(
                        "/api/v1/meal-analyses/"
                                + analysis.getId()
                                + "/image"
                );
        verifyNoInteractions(
                imageOptimizationService,
                mealVisionAnalyzer,
                imageStorage
        );
    }

    private MealAnalysisRequest request() {
        return new MealAnalysisRequest(
                MealType.LUNCH,
                OffsetDateTime.parse("2026-08-13T12:30:00+09:00"),
                DietGoal.WEIGHT_LOSS,
                "밥은 반 공기"
        );
    }

    private OptimizedImage optimizedImage() {
        return new OptimizedImage(
                new byte[]{1, 2, 3},
                "image/jpeg",
                640,
                480,
                3,
                "hash"
        );
    }

    private MealAiAnalysisResult validResult() {
        MealAiAnalysisResult result = new MealAiAnalysisResult();
        ImageQuality quality = new ImageQuality();
        quality.score = 0.9;
        quality.isSufficient = true;
        quality.issues = List.of();
        quality.retakeGuide = "다시 촬영해 주세요.";
        result.imageQuality = quality;

        FoodItemResult food = new FoodItemResult();
        food.name = "비빔밥";
        food.category = "MAIN_DISH";
        food.cookingMethod = "MIXED";
        food.portionDescription = "1인분";
        food.estimatedWeightGrams = range(400, 550);
        food.estimatedCaloriesKcal = range(500, 700);
        food.confidence = 0.85;
        food.visibleEvidence = List.of("밥과 채소가 보임");
        food.uncertainties = List.of("양념 양은 확인 불가");
        result.foods = List.of(food);

        NutritionEstimate nutrition = new NutritionEstimate();
        nutrition.caloriesKcal = range(500, 700);
        nutrition.carbohydratesGrams = range(70, 90);
        nutrition.proteinGrams = range(18, 28);
        nutrition.fatGrams = range(10, 20);
        nutrition.sodiumLevel = "MEDIUM";
        nutrition.fiberLevel = "HIGH";
        result.totalNutrition = nutrition;

        DietEvaluation evaluation = new DietEvaluation();
        evaluation.balanceScore = 78;
        evaluation.summary = "채소가 포함된 균형 잡힌 식사입니다.";
        evaluation.positivePoints = List.of("채소가 다양합니다.");
        evaluation.cautionPoints = List.of("나트륨에 유의하세요.");
        evaluation.nextAction = "단백질을 보완해 보세요.";
        result.evaluation = evaluation;

        result.overallConfidence = 0.82;
        result.needsUserConfirmation = false;
        result.confirmationQuestions = List.of();
        result.globalUncertainties = List.of();
        return result;
    }

    private NumberRange range(double min, double max) {
        NumberRange range = new NumberRange();
        range.min = min;
        range.max = max;
        return range;
    }
}
