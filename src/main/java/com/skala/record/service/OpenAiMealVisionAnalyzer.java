package com.skala.record.service;

import com.openai.client.OpenAIClient;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIServiceException;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseInputImage;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.ResponseInputText;
import com.openai.models.responses.ResponseUsage;
import com.openai.models.responses.StructuredResponse;
import com.openai.models.responses.StructuredResponseCreateParams;
import com.skala.record.dto.MealAnalysisContext;
import com.skala.record.dto.MealVisionAnalysis;
import com.skala.record.config.OpenAiProperties;
import com.skala.record.dto.MealAiAnalysisResult;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.OptimizedImage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

@Component
public class OpenAiMealVisionAnalyzer implements MealVisionAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(
            OpenAiMealVisionAnalyzer.class
    );

    private final OpenAIClient client;
    private final OpenAiProperties properties;
    private final MealAnalysisPromptBuilder promptBuilder;

    public OpenAiMealVisionAnalyzer(
            OpenAIClient client,
            OpenAiProperties properties,
            MealAnalysisPromptBuilder promptBuilder
    ) {
        this.client = client;
        this.properties = properties;
        this.promptBuilder = promptBuilder;
    }

    @Override
    public MealVisionAnalysis analyze(
            OptimizedImage image,
            MealAnalysisContext context
    ) {
        if (!properties.isConfigured()) {
            throw new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI_NOT_CONFIGURED",
                    "OpenAI API 키가 설정되지 않았습니다."
            );
        }

        Instant startedAt = Instant.now();
        try {
            StructuredResponse<MealAiAnalysisResult> response =
                    client.responses().create(buildParams(image, context));
            MealAiAnalysisResult result = extractResult(response);
            ResponseUsage usage = response.usage().orElse(null);

            return new MealVisionAnalysis(
                    result,
                    response.id(),
                    usage == null ? 0 : usage.inputTokens(),
                    usage == null ? 0 : usage.outputTokens(),
                    usage == null ? 0
                            : usage.inputTokensDetails().cachedTokens(),
                    Duration.between(startedAt, Instant.now()).toMillis()
            );
        } catch (MealAnalysisException exception) {
            throw exception;
        } catch (OpenAIServiceException exception) {
            logProviderError(exception);
            throw mapServiceException(exception);
        } catch (OpenAIIoException exception) {
            throw new MealAnalysisException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "AI_TIMEOUT",
                    "AI 분석 응답이 지연되고 있습니다. 잠시 후 다시 시도해 주세요.",
                    exception
            );
        } catch (OpenAIInvalidDataException exception) {
            throw invalidResponse(exception);
        } catch (RuntimeException exception) {
            throw new MealAnalysisException(
                    HttpStatus.BAD_GATEWAY,
                    "AI_PROVIDER_ERROR",
                    "AI 분석을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.",
                    exception
            );
        }
    }

    private StructuredResponseCreateParams<MealAiAnalysisResult> buildParams(
            OptimizedImage image,
            MealAnalysisContext context
    ) {
        String dataUrl = "data:" + image.mimeType() + ";base64,"
                + Base64.getEncoder().encodeToString(image.bytes());

        ResponseInputItem.Message message = ResponseInputItem.Message.builder()
                .role(ResponseInputItem.Message.Role.USER)
                .addContent(ResponseInputText.builder()
                        .text(promptBuilder.build(context))
                        .build())
                .addContent(ResponseInputImage.builder()
                        .detail(ResponseInputImage.Detail.of(
                                properties.imageDetail()
                        ))
                        .imageUrl(dataUrl)
                        .build())
                .build();

        return ResponseCreateParams.builder()
                .model(properties.model())
                .instructions(promptBuilder.instructions())
                .inputOfResponse(List.of(
                        ResponseInputItem.ofMessage(message)
                ))
                .reasoning(Reasoning.builder()
                        .effort(ReasoningEffort.of(
                                properties.reasoningEffort()
                        ))
                        .build())
                .maxOutputTokens(properties.maxOutputTokens())
                .safetyIdentifier(context.safetyIdentifier())
                .store(properties.store())
                .text(MealAiAnalysisResult.class)
                .build();
    }

    private MealAiAnalysisResult extractResult(
            StructuredResponse<MealAiAnalysisResult> response
    ) {
        return response.output().stream()
                .filter(item -> item.isMessage())
                .flatMap(item -> item.asMessage().content().stream())
                .flatMap(content -> content.outputText().stream())
                .findFirst()
                .orElseThrow(() -> invalidResponse(null));
    }

    private MealAnalysisException mapServiceException(
            OpenAIServiceException exception
    ) {
        int status = exception.statusCode();
        if (status == 429) {
            return new MealAnalysisException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI_RATE_LIMITED",
                    "AI 요청이 많습니다. 잠시 후 다시 시도해 주세요.",
                    exception
            );
        }
        if (status == 401) {
            return new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI_UNAUTHORIZED",
                    "OpenAI API 인증에 실패했습니다. API 키와 프로젝트 설정을 확인해 주세요.",
                    exception
            );
        }
        if (status == 403) {
            return new MealAnalysisException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "AI_FORBIDDEN",
                    "OpenAI API 접근 권한이 없습니다. 프로젝트 권한과 접근 정책을 확인해 주세요.",
                    exception
            );
        }
        if (status >= 500) {
            return new MealAnalysisException(
                    HttpStatus.BAD_GATEWAY,
                    "AI_PROVIDER_ERROR",
                    "AI 분석 서비스를 일시적으로 사용할 수 없습니다.",
                    exception
            );
        }
        return new MealAnalysisException(
                HttpStatus.BAD_GATEWAY,
                "AI_REQUEST_REJECTED",
                "AI 분석 요청을 처리하지 못했습니다.",
                exception
        );
    }

    private void logProviderError(OpenAIServiceException exception) {
        log.warn(
                "OpenAI request rejected status={} code={} type={} param={} openAiRequestId={}",
                exception.statusCode(),
                exception.code().orElse("-"),
                exception.type().orElse("-"),
                exception.param().orElse("-"),
                exception.headers().values("x-request-id")
                        .stream()
                        .findFirst()
                        .orElse("-")
        );
    }

    private MealAnalysisException invalidResponse(Throwable cause) {
        return new MealAnalysisException(
                HttpStatus.BAD_GATEWAY,
                "AI_INVALID_RESPONSE",
                "AI 분석 결과를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.",
                cause
        );
    }
}
