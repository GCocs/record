package com.skala.record.dto;

import java.util.List;

public class MealAiAnalysisResult {
    public ImageQuality imageQuality;
    public List<FoodItemResult> foods;
    public NutritionEstimate totalNutrition;
    public DietEvaluation evaluation;
    public double overallConfidence;
    public boolean needsUserConfirmation;
    public List<String> confirmationQuestions;
    public List<String> globalUncertainties;

    public MealAiAnalysisResult() {
    }
}
