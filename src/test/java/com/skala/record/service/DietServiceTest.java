package com.skala.record.service;

import com.skala.record.entity.DietRecord;
import com.skala.record.repository.DietRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietServiceTest {

    @Mock
    private DietRecordRepository repository;

    private DietService dietService;

    @BeforeEach
    void setUp() {
        dietService = new DietService(repository);
    }

    @Test
    void deletesExistingRecord() {
        DietRecord record = new DietRecord();
        record.setId(42L);
        when(repository.findById(42L))
                .thenReturn(Optional.of(record));

        boolean deleted = dietService.deleteRecord(42L);

        assertThat(deleted).isTrue();
        verify(repository).delete(record);
    }

    @Test
    void returnsFalseWhenRecordDoesNotExist() {
        when(repository.findById(404L))
                .thenReturn(Optional.empty());

        boolean deleted = dietService.deleteRecord(404L);

        assertThat(deleted).isFalse();
        verify(repository, never()).delete(
                org.mockito.ArgumentMatchers.any(DietRecord.class)
        );
    }
}
