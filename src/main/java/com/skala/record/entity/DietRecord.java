package com.skala.record.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "diet_records")
@Getter @Setter
@NoArgsConstructor
public class DietRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private LocalDate recordDate; // 기록 날짜 (해당 날짜엔 1개의 기록만)

    private Double weight;
    private Integer sleepCondition;
    private String mealAmount;
    private String activityLevel;

    @Column(columnDefinition = "TEXT")
    private String aiFeedback; // 생성된 AI 코칭 결과 저장
}