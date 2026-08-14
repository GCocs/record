package com.skala.record.dto;

import java.util.List;

public class ImageQuality {
    public double score;
    public boolean isSufficient;
    public List<String> issues;
    public String retakeGuide;

    public ImageQuality() {
    }
}
