package com.skala.record.controller;

import com.skala.record.dto.MealAnalysisOperation;
import com.skala.record.dto.MealAnalysisHistoryResponse;
import com.skala.record.dto.MealAnalysisRequest;
import com.skala.record.dto.MealAnalysisResponse;
import com.skala.record.service.MealAnalysisService;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.StoredMealImage;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/meal-analyses")
public class MealAnalysisController {

    private final MealAnalysisService mealAnalysisService;

    public MealAnalysisController(MealAnalysisService mealAnalysisService) {
        this.mealAnalysisService = mealAnalysisService;
    }

    @Operation(summary = "음식 사진 식단 분석")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MealAnalysisResponse> analyze(
            @RequestHeader(value = "X-Request-Id", required = false)
            String requestId,
            @RequestPart(value = "image", required = false)
            MultipartFile image,
            @Valid @RequestPart("request")
            MealAnalysisRequest request
    ) {
        UUID parsedRequestId = parseRequestId(requestId);
        MealAnalysisOperation operation = mealAnalysisService.analyze(
                parsedRequestId,
                image,
                request
        );
        return ResponseEntity.status(
                operation.created() ? HttpStatus.CREATED : HttpStatus.OK
        ).body(operation.response());
    }

    @Operation(summary = "식단 분석 결과 조회")
    @GetMapping("/{analysisId}")
    public MealAnalysisResponse get(@PathVariable UUID analysisId) {
        return mealAnalysisService.get(analysisId);
    }

    @Operation(summary = "저장된 식단 분석 이력 조회")
    @GetMapping
    public List<MealAnalysisHistoryResponse> history(
            @RequestParam(defaultValue = "20") int limit
    ) {
        return mealAnalysisService.getHistory(limit);
    }

    @Operation(summary = "식단 분석 이미지 조회")
    @GetMapping("/{analysisId}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID analysisId) {
        StoredMealImage image = mealAnalysisService.getImage(analysisId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.mimeType()))
                .cacheControl(CacheControl.noStore())
                .body(image.bytes());
    }

    private UUID parseRequestId(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            throw new MealAnalysisException(
                    HttpStatus.BAD_REQUEST,
                    "REQUEST_ID_REQUIRED",
                    "X-Request-Id 헤더를 입력해 주세요."
            );
        }
        try {
            return UUID.fromString(requestId);
        } catch (IllegalArgumentException exception) {
            throw new MealAnalysisException(
                    HttpStatus.BAD_REQUEST,
                    "REQUEST_ID_INVALID",
                    "X-Request-Id는 UUID 형식이어야 합니다.",
                    exception
            );
        }
    }
}
