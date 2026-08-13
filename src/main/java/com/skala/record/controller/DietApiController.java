package com.skala.record.controller;

import com.skala.record.dto.RecordRequestDto;
import com.skala.record.entity.DietRecord;
import com.skala.record.service.DietService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DietApiController {

    private final DietService dietService;

    // [REQ-F01] 1. 데일리 기록 저장 (POST) 및 수정 (PUT) 통합 처리
    @PostMapping("/records")
    public ResponseEntity<Map<String, Long>> saveRecord(@Valid @RequestBody RecordRequestDto requestDto) {
        DietRecord saved = dietService.saveRecord(requestDto);
        return ResponseEntity.ok(Map.of("recordId", saved.getId()));
    }

    // 저장된 데일리 기록 삭제
    @DeleteMapping("/records/{recordId}")
    public ResponseEntity<Void> deleteRecord(
            @PathVariable Long recordId
    ) {
        if (!dietService.deleteRecord(recordId)) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }

    // [REQ-F03] 2. 특정 월의 기록 리스트 조회 (GET)
    @GetMapping("/records")
    public ResponseEntity<List<DietRecord>> getMonthlyRecords(@RequestParam String yearMonth) {
        return ResponseEntity.ok(dietService.getMonthlyRecords(yearMonth));
    }

    // [REQ-F04] 3. LLM 코칭 요청 (POST)
    @PostMapping("/coaching/generate")
    public ResponseEntity<Map<String, String>> generateCoaching(@RequestBody Map<String, Long> request) {
        Long recordId = request.get("recordId");
        String feedback = dietService.generateCoaching(recordId);
        return ResponseEntity.ok(Map.of("feedback", feedback));
    }

    // [보고서용] 월간 전체 기록 분석을 통한 LLM 총평 요약 요청
    @PostMapping("/coaching/monthly")
    public ResponseEntity<Map<String, String>> generateMonthlyCoaching(@RequestBody Map<String, String> request) {
        String yearMonth = request.get("yearMonth");
        String summary = dietService.generateMonthlySummary(yearMonth);
        return ResponseEntity.ok(Map.of("summary", summary));
    }

    // [REQ-F03] 4. 특정 연도의 전체 기록 리스트 조회 (GET)
    @GetMapping("/records/yearly")
    public ResponseEntity<List<DietRecord>> getYearlyRecords(@RequestParam int year) {
        return ResponseEntity.ok(dietService.getYearlyRecords(year));
    }

    // [보고서용] 5. 연간 LLM 총평 요약 요청 (POST)
    @PostMapping("/coaching/yearly")
    public ResponseEntity<Map<String, String>> generateYearlyCoaching(@RequestBody Map<String, Integer> request) {
        Integer year = request.get("year");
        String summary = dietService.generateYearlySummary(year);
        return ResponseEntity.ok(Map.of("summary", summary));
    }
}
