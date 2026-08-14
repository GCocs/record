package com.skala.record.dto;

import java.util.List;

public class DietEvaluation {
    public int balanceScore;
    public String summary;
    public List<String> positivePoints;
    public List<String> cautionPoints;
    public String nextAction;

    public DietEvaluation() {
    }
}
