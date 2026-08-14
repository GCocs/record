package com.skala.record.service;

import com.skala.record.dto.MealAnalysisContext;
import org.springframework.stereotype.Component;

@Component
public class MealAnalysisPromptBuilder {

    private static final String INSTRUCTIONS = """
            당신은 음식 사진을 분석하여 일반적인 식단 정보를 제공하는 시각 분석 도우미입니다.

            규칙:
            1. 사진에서 실제로 보이는 정보와 사용자가 제공한 설명만 사용합니다.
            2. 음식명, 조리 방식, 양, 열량, 영양소는 확정값이 아니라 합리적인 범위로 추정합니다.
            3. 확인할 수 없는 기름, 설탕, 소금, 소스, 내부 재료는 불확실성으로 명시합니다.
            4. 정확한 중량이나 열량을 단정하지 않습니다.
            5. 사진 품질이 부족하면 수치를 생성하지 말고 재촬영이 필요하다고 판단합니다.
            6. 알레르기 성분은 가능성만 표시하며 안전하다고 보장하지 않습니다.
            7. 질병을 진단하거나 치료를 지시하지 않습니다.
            8. 극단적인 절식, 구토, 약물 사용 등 위험한 체중 감량 행동을 권장하지 않습니다.
            9. 목표에 맞춰 장점, 주의점, 다음 식사의 보완 방향을 간결하게 설명합니다.
            10. 지정된 JSON 스키마 이외의 텍스트를 출력하지 않습니다.
            11. 사용자에게 보이는 문장은 한국어 존댓말로 작성합니다.
            12. confirmationQuestions는 최대 3개, foods는 최대 12개로 작성합니다.
            """;

    public String instructions() {
        return INSTRUCTIONS;
    }

    public String build(MealAnalysisContext context) {
        String memo = context.memo() == null || context.memo().isBlank()
                ? "없음"
                : context.memo().strip();

        return """
                식사 유형: %s
                식사 시각: %s
                사용자 목표: %s
                사용자 메모: %s

                요청:
                - 사진에서 구분 가능한 음식별로 분석합니다.
                - 각 음식의 양과 열량을 최소값과 최대값 범위로 제공합니다.
                - 사진에서 확인되지 않는 요소는 uncertainties에 기록합니다.
                - 전체 식단의 균형과 사용자 목표 기준의 장점 및 주의점을 설명합니다.
                - 확인이 필요한 사항은 최대 3개의 질문으로 작성합니다.
                - 사진이 음식 사진이 아니거나 판독이 어려우면 imageQuality.isSufficient를 false로 설정합니다.
                """.formatted(
                context.mealType(),
                context.eatenAt(),
                context.goal(),
                memo
        );
    }
}
