package com.skala.record.service;

import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.dto.DietEvaluation;
import com.skala.record.dto.FoodItemResult;
import com.skala.record.dto.ImageQuality;
import com.skala.record.dto.MealAiAnalysisResult;
import com.skala.record.dto.NumberRange;
import com.skala.record.dto.NutritionEstimate;
import com.skala.record.dto.ValidatedMealAnalysis;
import com.skala.record.exception.MealAnalysisException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MealAnalysisResultValidator {

    private static final int MAX_TEXT_LENGTH = 500;

    public ValidatedMealAnalysis validate(MealAiAnalysisResult result) {
        if (result == null || result.imageQuality == null) {
            throw invalidResponse();
        }

        normalize(result);

        if (!inUnitRange(result.imageQuality.score)
                || !inUnitRange(result.overallConfidence)
                || result.evaluation == null
                || result.evaluation.balanceScore < 0
                || result.evaluation.balanceScore > 100) {
            return reviewRequired(result);
        }

        if (!result.imageQuality.isSufficient
                || result.foods == null
                || result.foods.isEmpty()) {
            result.foods = List.of();
            result.totalNutrition = null;
            result.evaluation = null;
            String message = result.imageQuality.retakeGuide == null
                    || result.imageQuality.retakeGuide.isBlank()
                    ? "전체 음식이 잘 보이도록 밝은 곳에서 다시 촬영해 주세요."
                    : result.imageQuality.retakeGuide;
            return new ValidatedMealAnalysis(
                    MealAnalysisStatus.NEEDS_RETAKE,
                    result,
                    message
            );
        }

        if (!validFoodRanges(result.foods)
                || !validNutrition(result.totalNutrition)
                || caloriesAreContradictory(result)) {
            return reviewRequired(result);
        }

        return new ValidatedMealAnalysis(
                MealAnalysisStatus.COMPLETED,
                result,
                null
        );
    }

    private void normalize(MealAiAnalysisResult result) {
        ImageQuality quality = result.imageQuality;
        quality.issues = sanitizeList(quality.issues, 8);
        quality.retakeGuide = sanitize(quality.retakeGuide);

        result.confirmationQuestions = sanitizeList(
                result.confirmationQuestions,
                3
        );
        result.globalUncertainties = sanitizeList(
                result.globalUncertainties,
                10
        );

        if (result.foods == null) {
            result.foods = List.of();
        } else {
            result.foods = new ArrayList<>(
                    result.foods.stream().limit(12).toList()
            );
            for (FoodItemResult food : result.foods) {
                if (food == null) {
                    continue;
                }
                food.name = sanitize(food.name);
                food.category = sanitize(food.category);
                food.cookingMethod = sanitize(food.cookingMethod);
                food.portionDescription = sanitize(food.portionDescription);
                food.visibleEvidence = sanitizeList(food.visibleEvidence, 8);
                food.uncertainties = sanitizeList(food.uncertainties, 8);
            }
        }

        if (result.evaluation != null) {
            DietEvaluation evaluation = result.evaluation;
            evaluation.summary = sanitize(evaluation.summary);
            evaluation.nextAction = sanitize(evaluation.nextAction);
            evaluation.positivePoints = sanitizeList(
                    evaluation.positivePoints,
                    8
            );
            evaluation.cautionPoints = sanitizeList(
                    evaluation.cautionPoints,
                    8
            );
        }
    }

    private boolean validFoodRanges(List<FoodItemResult> foods) {
        for (FoodItemResult food : foods) {
            if (food == null
                    || !inUnitRange(food.confidence)
                    || !validRange(food.estimatedWeightGrams, 3000)
                    || !validRange(food.estimatedCaloriesKcal, 5000)) {
                return false;
            }
        }
        return true;
    }

    private boolean validNutrition(NutritionEstimate nutrition) {
        return nutrition != null
                && validRange(nutrition.caloriesKcal, 8000)
                && validRange(nutrition.carbohydratesGrams, 1000)
                && validRange(nutrition.proteinGrams, 1000)
                && validRange(nutrition.fatGrams, 1000);
    }

    private boolean caloriesAreContradictory(MealAiAnalysisResult result) {
        double foodMinimum = result.foods.stream()
                .map(food -> food.estimatedCaloriesKcal)
                .mapToDouble(range -> range.min)
                .sum();
        double foodMaximum = result.foods.stream()
                .map(food -> food.estimatedCaloriesKcal)
                .mapToDouble(range -> range.max)
                .sum();
        NumberRange total = result.totalNutrition.caloriesKcal;

        return foodMinimum > total.max * 1.5
                || foodMaximum * 1.5 < total.min;
    }

    private boolean validRange(NumberRange range, double upperBound) {
        return range != null
                && Double.isFinite(range.min)
                && Double.isFinite(range.max)
                && range.min >= 0
                && range.max >= range.min
                && range.max <= upperBound;
    }

    private boolean inUnitRange(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    private ValidatedMealAnalysis reviewRequired(
            MealAiAnalysisResult result
    ) {
        result.totalNutrition = null;
        result.evaluation = null;
        return new ValidatedMealAnalysis(
                MealAnalysisStatus.REVIEW_REQUIRED,
                result,
                "분석값의 일관성을 자동으로 확인하지 못했습니다. 사진과 입력 내용을 확인해 주세요."
        );
    }

    private List<String> sanitizeList(List<String> values, int maxSize) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .limit(maxSize)
                .map(this::sanitize)
                .toList();
    }

    private String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String sanitized = value
                .replaceAll("(?is)<script[^>]*>.*?</script>", "")
                .replaceAll("(?s)<[^>]*>", "")
                .strip();
        if (sanitized.length() > MAX_TEXT_LENGTH) {
            return sanitized.substring(0, MAX_TEXT_LENGTH);
        }
        return sanitized;
    }

    private MealAnalysisException invalidResponse() {
        return new MealAnalysisException(
                HttpStatus.BAD_GATEWAY,
                "AI_INVALID_RESPONSE",
                "AI 분석 결과를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요."
        );
    }
}
