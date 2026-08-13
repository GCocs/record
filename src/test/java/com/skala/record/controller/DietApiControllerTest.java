package com.skala.record.controller;

import com.skala.record.service.DietService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietApiControllerTest {

    @Mock
    private DietService dietService;

    private DietApiController controller;

    @BeforeEach
    void setUp() {
        controller = new DietApiController(dietService);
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
