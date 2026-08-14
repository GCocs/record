package com.skala.record.service;

import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.dto.DietEvaluation;
import com.skala.record.dto.FoodItemResult;
import com.skala.record.dto.ImageQuality;
import com.skala.record.dto.MealAiAnalysisResult;
import com.skala.record.dto.NumberRange;
import com.skala.record.dto.NutritionEstimate;
import com.skala.record.dto.ValidatedMealAnalysis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MealAnalysisResultValidatorTest {

    private MealAnalysisResultValidator validator;

    @BeforeEach
    void setUp() {
        validator = new MealAnalysisResultValidator();
    }

    @Test
    void acceptsConsistentAnalysisAndLimitsQuestions() {
        MealAiAnalysisResult result = validResult();
        result.confirmationQuestions = List.of("1", "2", "3", "4");

        ValidatedMealAnalysis validated = validator.validate(result);

        assertThat(validated.status()).isEqualTo(MealAnalysisStatus.COMPLETED);
        assertThat(validated.result().confirmationQuestions)
                .containsExactly("1", "2", "3");
    }

    @Test
    void returnsNeedsRetakeAndHidesNutritionWhenImageIsInsufficient() {
        MealAiAnalysisResult result = validResult();
        result.imageQuality.isSufficient = false;
        result.imageQuality.retakeGuide = "밝은 곳에서 다시 촬영해 주세요.";

        ValidatedMealAnalysis validated = validator.validate(result);

        assertThat(validated.status()).isEqualTo(MealAnalysisStatus.NEEDS_RETAKE);
        assertThat(validated.result().foods).isEmpty();
        assertThat(validated.result().totalNutrition).isNull();
        assertThat(validated.result().evaluation).isNull();
    }

    @Test
    void returnsReviewRequiredForInvalidRange() {
        MealAiAnalysisResult result = validResult();
        result.foods.getFirst().estimatedCaloriesKcal = range(500, 300);

        ValidatedMealAnalysis validated = validator.validate(result);

        assertThat(validated.status())
                .isEqualTo(MealAnalysisStatus.REVIEW_REQUIRED);
        assertThat(validated.result().totalNutrition).isNull();
    }

    @Test
    void removesHtmlAndScriptFromModelText() {
        MealAiAnalysisResult result = validResult();
        result.evaluation.summary = "<script>alert(1)</script><b>균형 잡힌 식사</b>";

        ValidatedMealAnalysis validated = validator.validate(result);

        assertThat(validated.result().evaluation.summary)
                .isEqualTo("균형 잡힌 식사");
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
        evaluation.cautionPoints = List.of("양념의 나트륨에 유의하세요.");
        evaluation.nextAction = "다음 식사는 단백질을 보완해 보세요.";
        result.evaluation = evaluation;

        result.overallConfidence = 0.82;
        result.needsUserConfirmation = true;
        result.confirmationQuestions = List.of("밥 양이 한 공기였나요?");
        result.globalUncertainties = List.of("참기름 양을 확인할 수 없습니다.");
        return result;
    }

    private NumberRange range(double min, double max) {
        NumberRange range = new NumberRange();
        range.min = min;
        range.max = max;
        return range;
    }
}
