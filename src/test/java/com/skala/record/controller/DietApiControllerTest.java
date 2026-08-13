package com.skala.record.controller;

import com.skala.record.exception.GlobalExceptionHandler;
import com.skala.record.service.DietService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietApiControllerTest {

    @Mock
    private DietService dietService;

    private DietApiController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        controller = new DietApiController(dietService);
        mockMvc = standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void rejectsZeroWeight() throws Exception {
        mockMvc.perform(post("/api/v1/records")
                        .contentType("application/json")
                        .content("""
                                {
                                  "recordDate": "2026-08-13",
                                  "weight": 0,
                                  "sleepCondition": 3,
                                  "mealAmount": "보통",
                                  "activityLevel": "보통"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("몸무게는 0보다 커야 합니다."));

        verifyNoInteractions(dietService);
    }

    @Test
    void rejectsNegativeWeight() throws Exception {
        mockMvc.perform(post("/api/v1/records")
                        .contentType("application/json")
                        .content("""
                                {
                                  "recordDate": "2026-08-13",
                                  "weight": -1,
                                  "sleepCondition": 3,
                                  "mealAmount": "보통",
                                  "activityLevel": "보통"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("몸무게는 0보다 커야 합니다."));

        verifyNoInteractions(dietService);
    }

    @Test
    void returnsNoContentAfterDeletingRecord() {
        when(dietService.deleteRecord(42L)).thenReturn(true);

        ResponseEntity<Void> response =
                controller.deleteRecord(42L);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(response.getBody()).isNull();
        verify(dietService).deleteRecord(42L);
    }

    @Test
    void returnsNotFoundWhenRecordDoesNotExist() {
        when(dietService.deleteRecord(404L)).thenReturn(false);

        ResponseEntity<Void> response =
                controller.deleteRecord(404L);

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verify(dietService).deleteRecord(404L);
    }
}
