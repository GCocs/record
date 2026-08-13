package com.skala.record.service;

import com.skala.record.dto.RecordRequestDto;
import com.skala.record.entity.DietRecord;
import com.skala.record.repository.DietRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DietService {

    private final DietRecordRepository repository;

    // 1. 기록 저장/수정
    @Transactional
    public DietRecord saveRecord(RecordRequestDto dto) {
        DietRecord record = repository.findByRecordDate(dto.getRecordDate())
                .orElse(new DietRecord());

        record.setRecordDate(dto.getRecordDate());
        record.setWeight(dto.getWeight());
        record.setSleepCondition(dto.getSleepCondition());
        record.setMealAmount(dto.getMealAmount());
        record.setActivityLevel(dto.getActivityLevel());

        return repository.save(record);
    }

    // 저장된 기록 삭제
    @Transactional
    public boolean deleteRecord(Long recordId) {
        return repository.findById(recordId)
                .map(record -> {
                    repository.delete(record);
                    return true;
                })
                .orElse(false);
    }

    // 2. 월별 기록 조회
    @Transactional(readOnly = true)
    public List<DietRecord> getMonthlyRecords(String yearMonth) {
        YearMonth ym = YearMonth.parse(yearMonth);
        LocalDate startDate = ym.atDay(1);
        LocalDate endDate = ym.atEndOfMonth();
        return repository.findByRecordDateBetween(startDate, endDate);
    }

    // 3. LLM 코칭 생성 (최근 7일 데이터 포함)
    @Transactional
    public String generateCoaching(Long recordId) {
        DietRecord todayRecord = repository.findById(recordId)
                .orElseThrow(() -> new IllegalArgumentException("기록을 찾을 수 없습니다."));

        // 최근 7일 기록 가져오기
        List<DietRecord> pastRecords = repository.findTop7ByRecordDateLessThanOrderByRecordDateDesc(todayRecord.getRecordDate());
        
        // 프롬프트 생성
        String prompt = buildPrompt(todayRecord, pastRecords);
        
        // TODO: 실제 OpenAI / Gemini API 호출 (여기서는 Mock 응답으로 대체)
        String llmResponse = callLlmApiMock(prompt);
        
        todayRecord.setAiFeedback(llmResponse);
        repository.save(todayRecord);
        
        return llmResponse;
    }

    private String buildPrompt(DietRecord today, List<DietRecord> pastRecords) {
        String pastWeights = pastRecords.stream()
                .map(r -> r.getRecordDate() + ":" + r.getWeight() + "kg")
                .collect(Collectors.joining(", "));

        return String.format(
            "사용자의 오늘 데이터 - 체중: %skg, 수면상태: %d/5, 전날식사량: %s, 활동량: %s. " +
            "최근 7일 체중 추이: [%s]. " +
            "이 데이터를 바탕으로 다이어트 조언을 3문장 이내로 해줘.",
            today.getWeight(), today.getSleepCondition(), today.getMealAmount(), today.getActivityLevel(), pastWeights
        );
    }

    private String callLlmApiMock(String prompt) {
        // 실제 HTTP 요청(WebClient/RestTemplate)이 들어갈 자리입니다.
        return "🤖 [AI 코칭 결과]<br>최근 체중 추이를 보니 관리를 잘하고 계십니다! " + "오늘 활동량에 맞춰 수분을 충분히 섭취하시고, 내일도 이 페이스를 유지해 보세요.";
    }

    // 월간 데이터 분석 및 LLM 총평 생성 (Mock)
    @Transactional
    public String generateMonthlySummary(String yearMonth) {
        List<DietRecord> records = getMonthlyRecords(yearMonth);
        
        if (records.isEmpty()) {
            return "이번 달 기록이 없습니다. 다음 달에는 꾸준히 기록해 보아요!";
        }
        
        double firstWeight = records.get(0).getWeight();
        double lastWeight = records.get(records.size() - 1).getWeight();
        double diff = firstWeight - lastWeight;

        // TODO: 실제 LLM API에 records 데이터를 통째로 던져서 분석 요청
        return String.format(
            "📈 [월간 다이어트 리포트]<br>이번 달은 총 %d일을 기록하셨네요! " +
            "월초 대비 체중이 <strong>%.1fkg %s</strong>하셨습니다. " +
            "수면 패턴이 대체로 규칙적이어서 좋은 컨디션을 유지한 것이 큰 도움이 되었습니다. 다음 달도 화이팅입니다!", 
            records.size(), Math.abs(diff), (diff > 0 ? "감소" : "증가")
        );
    }

    // [연간] 전체 기록 조회
    @Transactional(readOnly = true)
    public List<DietRecord> getYearlyRecords(int year) {
        LocalDate startDate = LocalDate.of(year, 1, 1);
        LocalDate endDate = LocalDate.of(year, 12, 31);
        return repository.findByRecordDateBetween(startDate, endDate);
    }

    // [연간] LLM 총평 생성 (Mock)
    @Transactional
    public String generateYearlySummary(int year) {
        List<DietRecord> records = getYearlyRecords(year);
        
        if (records.isEmpty()) {
            return year + "년에는 아직 기록이 없습니다. 새로운 마음으로 시작해 보세요!";
        }
        
        double firstWeight = records.get(0).getWeight();
        double lastWeight = records.get(records.size() - 1).getWeight();
        double diff = firstWeight - lastWeight;

        // TODO: 실제 LLM API 연동
        return String.format(
            "🏆 [%d년 연간 다이어트 리포트]<br>올해는 총 %d번의 기록을 남기셨군요! 대단한 꾸준함입니다. " +
            "연초 대비 체중이 <strong>%.1fkg %s</strong>하셨습니다. " +
            "특히 하반기에 활동량이 꾸준히 증가한 점이 아주 긍정적입니다. 내년에도 이 좋은 습관을 이어가시길 응원합니다!", 
            year, records.size(), Math.abs(diff), (diff > 0 ? "감소" : "증가")
        );
    }
}
