package com.skala.record.service;

import com.openai.client.OpenAIClient;
import com.openai.core.http.Headers;
import com.openai.errors.OpenAIServiceException;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseInputContent;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.StructuredResponseCreateParams;
import com.openai.services.blocking.ResponseService;
import com.skala.record.dto.MealAnalysisContext;
import com.skala.record.config.OpenAiProperties;
import com.skala.record.entity.DietGoal;
import com.skala.record.entity.MealType;
import com.skala.record.exception.MealAnalysisException;
import com.skala.record.dto.OptimizedImage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenAiMealVisionAnalyzerTest {

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void buildsTerraHighDetailStructuredResponseRequest() {
        OpenAIClient client = mock(OpenAIClient.class);
        ResponseService responseService = mock(ResponseService.class);
        when(client.responses()).thenReturn(responseService);
        when(responseService.create(any(StructuredResponseCreateParams.class)))
                .thenThrow(new RuntimeException("stop after capturing request"));

        OpenAiProperties properties = new OpenAiProperties(
                "test-key",
                "gpt-5.6-terra",
                "low",
                "high",
                1800,
                45,
                2,
                false,
                "meal-analysis-v1"
        );
        OpenAiMealVisionAnalyzer analyzer = new OpenAiMealVisionAnalyzer(
                client,
                properties,
                new MealAnalysisPromptBuilder()
        );

        assertThatThrownBy(() -> analyzer.analyze(
                new OptimizedImage(
                        new byte[]{1, 2, 3},
                        "image/jpeg",
                        640,
                        480,
                        3,
                        "hash"
                ),
                new MealAnalysisContext(
                        MealType.LUNCH,
                        OffsetDateTime.parse("2026-08-13T12:30:00+09:00"),
                        DietGoal.WEIGHT_LOSS,
                        "밥은 반 공기",
                        "safe-user-hash"
                )
        )).isInstanceOf(MealAnalysisException.class);

        ArgumentCaptor<StructuredResponseCreateParams> captor =
                ArgumentCaptor.forClass(StructuredResponseCreateParams.class);
        verify(responseService).create(captor.capture());

        ResponseCreateParams raw = captor.getValue().rawParams();
        assertThat(raw.model().orElseThrow().asString())
                .isEqualTo("gpt-5.6-terra");
        assertThat(raw.store()).contains(false);
        assertThat(raw.maxOutputTokens()).contains(1800L);
        assertThat(raw.reasoning().orElseThrow().effort().orElseThrow().asString())
                .isEqualTo("low");
        assertThat(captor.getValue().responseType().getSimpleName())
                .isEqualTo("MealAiAnalysisResult");

        List<ResponseInputItem> items = raw.input()
                .orElseThrow()
                .asResponse();
        List<ResponseInputContent> content = items.getFirst()
                .asMessage()
                .content();
        assertThat(content).anySatisfy(part -> {
            assertThat(part.isInputImage()).isTrue();
            assertThat(part.asInputImage().detail().asString()).isEqualTo("high");
            assertThat(part.asInputImage().imageUrl().orElseThrow())
                    .startsWith("data:image/jpeg;base64,");
        });
        assertThat(content).anySatisfy(part -> {
            assertThat(part.isInputText()).isTrue();
            assertThat(part.asInputText().text()).contains("식사 유형: LUNCH");
        });
    }

    @Test
    void rejectsAnalysisWhenApiKeyIsMissing() {
        OpenAIClient client = mock(OpenAIClient.class);
        OpenAiMealVisionAnalyzer analyzer = new OpenAiMealVisionAnalyzer(
                client,
                new OpenAiProperties(
                        "",
                        "gpt-5.6-terra",
                        "low",
                        "high",
                        1800,
                        45,
                        2,
                        false,
                        "meal-analysis-v1"
                ),
                new MealAnalysisPromptBuilder()
        );

        assertThatThrownBy(() -> analyzer.analyze(
                new OptimizedImage(new byte[]{1}, "image/jpeg", 640, 480, 1, "hash"),
                new MealAnalysisContext(
                        MealType.LUNCH,
                        OffsetDateTime.now(),
                        DietGoal.BALANCED_DIET,
                        null,
                        "safe-user-hash"
                )
        )).isInstanceOfSatisfying(MealAnalysisException.class, exception ->
                assertThat(exception.code()).isEqualTo("AI_NOT_CONFIGURED")
        );
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void distinguishesUnauthorizedProviderResponse() {
        OpenAIServiceException providerException = providerException(
                401,
                "invalid_api_key"
        );
        OpenAiMealVisionAnalyzer analyzer = analyzerThrowing(providerException);

        assertThatThrownBy(() -> analyze(analyzer))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception -> {
                    assertThat(exception.code()).isEqualTo("AI_UNAUTHORIZED");
                    assertThat(exception.status()).isEqualTo(
                            HttpStatus.INTERNAL_SERVER_ERROR
                    );
                });
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void distinguishesForbiddenProviderResponse() {
        OpenAIServiceException providerException = providerException(
                403,
                "permission_denied"
        );
        OpenAiMealVisionAnalyzer analyzer = analyzerThrowing(providerException);

        assertThatThrownBy(() -> analyze(analyzer))
                .isInstanceOfSatisfying(MealAnalysisException.class, exception -> {
                    assertThat(exception.code()).isEqualTo("AI_FORBIDDEN");
                    assertThat(exception.status()).isEqualTo(
                            HttpStatus.INTERNAL_SERVER_ERROR
                    );
                });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private OpenAiMealVisionAnalyzer analyzerThrowing(
            OpenAIServiceException providerException
    ) {
        OpenAIClient client = mock(OpenAIClient.class);
        ResponseService responseService = mock(ResponseService.class);
        when(client.responses()).thenReturn(responseService);
        when(responseService.create(any(StructuredResponseCreateParams.class)))
                .thenThrow(providerException);

        return new OpenAiMealVisionAnalyzer(
                client,
                configuredProperties(),
                new MealAnalysisPromptBuilder()
        );
    }

    private OpenAIServiceException providerException(int status, String code) {
        OpenAIServiceException exception = mock(OpenAIServiceException.class);
        when(exception.statusCode()).thenReturn(status);
        when(exception.code()).thenReturn(Optional.of(code));
        when(exception.type()).thenReturn(Optional.of("provider_error"));
        when(exception.param()).thenReturn(Optional.empty());
        when(exception.headers()).thenReturn(Headers.builder()
                .put("x-request-id", "req-test")
                .build());
        return exception;
    }

    private void analyze(OpenAiMealVisionAnalyzer analyzer) {
        analyzer.analyze(
                new OptimizedImage(
                        new byte[]{1},
                        "image/jpeg",
                        640,
                        480,
                        1,
                        "hash"
                ),
                new MealAnalysisContext(
                        MealType.LUNCH,
                        OffsetDateTime.now(),
                        DietGoal.BALANCED_DIET,
                        null,
                        "safe-user-hash"
                )
        );
    }

    private OpenAiProperties configuredProperties() {
        return new OpenAiProperties(
                "test-key",
                "gpt-5.6-terra",
                "low",
                "high",
                1800,
                45,
                2,
                false,
                "meal-analysis-v1"
        );
    }
}
