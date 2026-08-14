package com.skala.record.controller;

import com.skala.record.dto.MealAnalysisHistoryResponse;
import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.entity.MealType;
import com.skala.record.service.MealAnalysisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@ExtendWith(MockitoExtension.class)
class MealAnalysisControllerTest {

    @Mock
    private MealAnalysisService mealAnalysisService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(
                new MealAnalysisController(mealAnalysisService)
        ).build();
    }

    @Test
    void returnsSavedMealAnalysisHistory() throws Exception {
        UUID analysisId = UUID.randomUUID();
        OffsetDateTime eatenAt = OffsetDateTime.parse(
                "2026-08-14T12:30:00+09:00"
        );
        when(mealAnalysisService.getHistory(20)).thenReturn(List.of(
                new MealAnalysisHistoryResponse(
                        analysisId,
                        MealAnalysisStatus.COMPLETED,
                        MealType.LUNCH,
                        eatenAt,
                        "/api/v1/meal-analyses/" + analysisId + "/image",
                        500.0,
                        700.0,
                        78,
                        0.82,
                        eatenAt
                )
        ));

        mockMvc.perform(get("/api/v1/meal-analyses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].analysisId")
                        .value(analysisId.toString()))
                .andExpect(jsonPath("$[0].mealType").value("LUNCH"))
                .andExpect(jsonPath("$[0].balanceScore").value(78));

        verify(mealAnalysisService).getHistory(20);
    }
}
