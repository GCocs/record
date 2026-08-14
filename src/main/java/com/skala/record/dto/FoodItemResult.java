package com.skala.record.dto;

import java.util.List;

public class FoodItemResult {
    public String name;
    public String category;
    public String cookingMethod;
    public String portionDescription;
    public NumberRange estimatedWeightGrams;
    public NumberRange estimatedCaloriesKcal;
    public double confidence;
    public List<String> visibleEvidence;
    public List<String> uncertainties;

    public FoodItemResult() {
    }
}
