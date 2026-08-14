package com.skala.record.exception;

import com.skala.record.dto.MealAnalysisErrorResponse;
import com.skala.record.exception.MealAnalysisException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MealAnalysisException.class)
    public ResponseEntity<MealAnalysisErrorResponse> handleMealAnalysisException(
            MealAnalysisException exception
    ) {
        return ResponseEntity.status(exception.status())
                .body(new MealAnalysisErrorResponse(
                        exception.code(),
                        exception.getMessage()
                ));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<MealAnalysisErrorResponse> handleMaxUploadSize() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new MealAnalysisErrorResponse(
                        "MEAL_IMAGE_TOO_LARGE",
                        "이미지는 10MB 이하로 등록해 주세요."
                ));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<MealAnalysisErrorResponse> handleMissingPart(
            MissingServletRequestPartException exception
    ) {
        boolean imageMissing = "image".equals(exception.getRequestPartName());
        return ResponseEntity.badRequest()
                .body(new MealAnalysisErrorResponse(
                        imageMissing
                                ? "MEAL_IMAGE_REQUIRED"
                                : "MEAL_REQUEST_REQUIRED",
                        imageMissing
                                ? "음식 사진을 등록해 주세요."
                                : "식사 정보를 입력해 주세요."
                ));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<MealAnalysisErrorResponse> handleUnsupportedMediaType() {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(new MealAnalysisErrorResponse(
                        "MEAL_IMAGE_UNSUPPORTED_FORMAT",
                        "JPEG 또는 PNG 이미지만 등록할 수 있습니다."
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<MealAnalysisErrorResponse> handleUnreadableMessage() {
        return ResponseEntity.badRequest()
                .body(new MealAnalysisErrorResponse(
                        "INVALID_REQUEST",
                        "요청 형식이나 입력값을 확인해 주세요."
                ));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationException(
            MethodArgumentNotValidException exception
    ) {
        String message = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(fieldError -> fieldError.getDefaultMessage())
                .orElse("입력값을 확인해 주세요.");

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "code", "INVALID_REQUEST",
                        "message", message
                ));
    }
}
