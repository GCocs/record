package com.skala.record.repository;

import com.skala.record.entity.DietRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DietRecordRepository extends JpaRepository<DietRecord, Long> {
    Optional<DietRecord> findByRecordDate(LocalDate recordDate);
    
    // 1. 특정 월의 전체 기록 조회 (달력 렌더링용)
    List<DietRecord> findByRecordDateBetween(LocalDate startDate, LocalDate endDate);
    
    // 2. 특정 일자 기준 과거 7일의 기록 조회 (LLM 프롬프트 데이터용)
    List<DietRecord> findTop7ByRecordDateLessThanOrderByRecordDateDesc(LocalDate date);
}
