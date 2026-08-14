# Spring Boot 기반 GPT-5.6 Terra 음식 이미지 식단 분석 구현 워크플로우

> 문서 목적: 기존 Spring Boot 서비스에 음식 이미지 식단 분석 기능을 직접 추가할 수 있도록, AI 코딩 도구가 구현 순서와 책임 범위를 명확히 이해하게 만드는 개발 명세서
>
> 작성 기준일: 2026-08-13
> 기본 모델: `gpt-5.6-terra`
> API 방식: OpenAI Responses API
> 이미지 설정: 긴 변 최대 1280px, JPEG 품질 85%, `detail: high`
> 추론 설정: `reasoning.effort: low`

---

## 1. 핵심 설계 결정

이 기능을 위해 FastAPI 서버나 별도 AI 마이크로서비스를 새로 만들지 않는다.

기존 Spring Boot 애플리케이션 내부에 `meal-analysis` 기능 모듈을 추가하고, OpenAI는 외부 API 제공자로만 연동한다. 초기 구조는 모듈형 모놀리스에 가깝게 유지한다.

```text
사용자 앱 또는 웹
        ↓
기존 Spring Boot 서비스
  ├─ 음식 이미지 업로드
  ├─ 이미지 검증 및 최적화
  ├─ OpenAI Responses API 호출
  ├─ 분석 결과 검증
  ├─ 이미지 및 분석 결과 저장
  └─ 분석 결과 반환
        ↓
기존 DB + S3/MinIO 등 이미지 저장소
```

### 별도 MSA를 만들지 않는 이유

- OpenAI 호출만을 위해 별도 서버를 만들면 서비스 간 통신, 인증, 배포, 로그 추적, 장애 대응 부담이 커진다.
- Java에서도 이미지 입력, Responses API, Structured Outputs를 사용할 수 있다.
- 기존 회원, 인증, 식단 기록, 결제, 사용자 프로필과 자연스럽게 연결할 수 있다.
- 트래픽이나 자체 비전 모델 운영 필요성이 생길 때 나중에 분리해도 늦지 않다.

---

## 2. 목표와 범위

### 2.1 MVP 목표

사용자가 음식 사진을 촬영하거나 갤러리에서 등록하면 다음 과정을 거쳐 식단 분석 결과를 제공한다.

```text
사진 촬영 또는 등록
→ 이미지 업로드
→ 파일 검증
→ 이미지 회전 보정 및 메타데이터 제거
→ 긴 변 1280px 이하로 축소
→ JPEG 품질 85%로 압축
→ GPT-5.6 Terra 이미지 분석
→ 구조화된 JSON 결과 수신
→ 결과 유효성 검증
→ 이미지와 분석 결과 저장
→ 사용자 화면에 결과 출력
```

### 2.2 MVP 포함 기능

- 음식 사진 1장 업로드
- 식사 유형과 사용자 메모 입력
- 이미지 형식, 파일 크기, 해상도 검증
- EXIF 방향 보정
- GPS와 촬영기기 정보 등 메타데이터 제거
- 이미지 리사이징과 JPEG 압축
- `gpt-5.6-terra` 이미지 분석
- Structured Outputs 기반 응답 DTO 변환
- 음식 후보, 조리 방식, 양과 열량 범위, 영양 균형, 주의점 출력
- 분석의 불확실성과 사용자 확인 질문 출력
- DB 및 이미지 저장소 저장
- 실패 원인에 맞는 예외 응답
- 분석 지연 시간과 토큰 사용량 기록

### 2.3 MVP에서 제외할 기능

- 사진만으로 음식의 정확한 무게를 측정하는 기능
- 정확한 열량이나 영양소를 보장하는 기능
- 질병 진단 또는 의료적 식단 처방
- 사진만 보고 알레르기 성분의 존재 여부를 확정하는 기능
- 별도의 FastAPI 서버 또는 AI 전용 MSA
- 자체 YOLO, 음식 분할, 깊이 추정 모델 운영
- 여러 장의 사진을 한 요청에서 비교하는 기능
- 실시간 스트리밍 응답

---

## 3. 구현 전 전제 조건

AI 코딩 도구는 새 프로젝트를 만들지 말고 현재 Spring Boot 프로젝트를 먼저 확인해야 한다.

확인 항목은 다음과 같다.

1. Java와 Spring Boot 버전
2. Gradle 또는 Maven 사용 여부
3. 기존 패키지 규칙
4. 인증 사용자 식별 방식
5. DB 종류와 JPA/MyBatis 사용 여부
6. 공통 응답 DTO와 예외 처리 방식
7. S3, MinIO 또는 로컬 파일 저장 모듈 존재 여부
8. UUID 또는 Long 타입의 기본 키 정책
9. 기존 로깅, 모니터링, 테스트 규칙
10. 기존 사용자 식단 목표 또는 건강 프로필 엔티티 존재 여부

### 구현 원칙

- 기존 인증과 공통 예외 구조를 재사용한다.
- 기존 코드 스타일과 패키지 규칙을 우선한다.
- 사용 중인 DB와 저장소를 임의로 교체하지 않는다.
- API 키를 코드나 `application.yml`에 직접 작성하지 않는다.
- 기존 기능을 대규모로 리팩터링하지 않는다.
- OpenAI 관련 코드는 인터페이스 뒤에 숨겨 나중에 모델이나 공급자를 교체할 수 있게 한다.

---

## 4. 전체 처리 흐름

### 4.1 전체 플로우

```mermaid
flowchart TD
    A[사용자 사진 촬영 또는 갤러리 선택] --> B[POST /api/v1/meal-analyses]
    B --> C[인증 사용자 확인]
    C --> D[요청 DTO 및 이미지 기본 검증]
    D -->|실패| E[400·413·415 오류 반환]
    D --> F[이미지 디코딩 및 실제 형식 확인]
    F --> G[EXIF 방향 보정]
    G --> H[메타데이터 제거]
    H --> I[긴 변 1280px 이하로 리사이징]
    I --> J[JPEG 품질 85% 압축]
    J --> K[분석 요청 레코드 REQUESTED 저장]
    K --> L[OpenAI Responses API 호출]
    L -->|일시적 오류| M[제한된 재시도]
    M --> L
    L -->|최종 실패| N[FAILED 상태 저장 및 오류 반환]
    L --> O[Structured Output DTO 변환]
    O --> P[결과 범위·일관성 검증]
    P -->|사진 판독 불가| Q[NEEDS_RETAKE 결과 저장]
    P -->|정상| R[최적화 이미지 저장]
    R --> S[분석 결과 COMPLETED 저장]
    S --> T[사용자에게 분석 결과 반환]
```

### 4.2 권장 시퀀스

```mermaid
sequenceDiagram
    participant U as Client
    participant C as MealAnalysisController
    participant S as MealAnalysisService
    participant I as ImageOptimizationService
    participant A as MealVisionAnalyzer
    participant O as OpenAI Responses API
    participant R as MealAnalysisRepository
    participant F as ImageStorage

    U->>C: multipart/form-data 업로드
    C->>S: analyze(command, image, userId, requestId)
    S->>I: validateAndOptimize(image)
    I-->>S: OptimizedImage
    S->>R: REQUESTED 레코드 저장
    S->>A: analyze(optimizedImage, context)
    A->>O: Terra + image + structured schema
    O-->>A: Structured response
    A-->>S: MealAiAnalysisResult
    S->>S: 결과 검증 및 정규화
    S->>F: 최적화 이미지 저장
    F-->>S: objectKey
    S->>R: COMPLETED 또는 NEEDS_RETAKE 업데이트
    S-->>C: MealAnalysisResponse
    C-->>U: 201 Created
```

### 4.3 트랜잭션 경계

OpenAI API 호출을 DB 트랜잭션 안에서 실행하지 않는다.

권장 순서는 다음과 같다.

```text
1. 이미지 검증 및 최적화
2. 짧은 트랜잭션으로 REQUESTED 상태 저장
3. 트랜잭션 종료
4. OpenAI API 호출
5. 결과 검증
6. 이미지 저장
7. 짧은 트랜잭션으로 COMPLETED 또는 NEEDS_RETAKE 업데이트
```

실패 시 별도의 짧은 트랜잭션으로 `FAILED` 상태와 오류 코드만 저장한다.

---

## 5. 권장 패키지 구조

실제 최상위 패키지명은 기존 프로젝트 규칙을 따른다.

```text
mealanalysis
├── api
│   ├── MealAnalysisController.java
│   ├── MealAnalysisRequest.java
│   ├── MealAnalysisResponse.java
│   └── MealAnalysisErrorResponse.java
│
├── application
│   ├── MealAnalysisService.java
│   ├── MealAnalysisCommand.java
│   ├── MealAnalysisResultValidator.java
│   └── MealAnalysisPromptBuilder.java
│
├── domain
│   ├── MealAnalysis.java
│   ├── MealAnalysisStatus.java
│   ├── MealType.java
│   ├── DietGoal.java
│   ├── MealAnalysisRepository.java
│   └── model
│       ├── FoodItemAnalysis.java
│       ├── NutritionEstimate.java
│       └── DietEvaluation.java
│
├── infrastructure
│   ├── image
│   │   ├── ImageOptimizationService.java
│   │   ├── OptimizedImage.java
│   │   └── ImageValidationPolicy.java
│   ├── openai
│   │   ├── MealVisionAnalyzer.java
│   │   ├── OpenAiMealVisionAnalyzer.java
│   │   ├── OpenAiMealAnalysisSchema.java
│   │   └── OpenAiAnalysisException.java
│   └── storage
│       ├── MealImageStorage.java
│       └── S3MealImageStorage.java
│
└── config
    ├── OpenAiConfig.java
    ├── OpenAiProperties.java
    └── MealImageProperties.java
```

### 핵심 인터페이스

```java
public interface MealVisionAnalyzer {
    MealAiAnalysisResult analyze(
            OptimizedImage image,
            MealAnalysisContext context
    );
}
```

`MealAnalysisService`는 OpenAI SDK의 구체 클래스에 직접 의존하지 않고 `MealVisionAnalyzer`만 의존한다.

---

## 6. API 명세

## 6.1 분석 요청

```http
POST /api/v1/meal-analyses
Content-Type: multipart/form-data
Authorization: Bearer {accessToken}
X-Request-Id: {UUID}
```

### Multipart 구성

| Part | 타입 | 필수 | 설명 |
|---|---|---:|---|
| `image` | File | Y | 음식 사진 1장 |
| `request` | application/json | Y | 식사 정보와 사용자 메모 |

### `request` 예시

```json
{
  "mealType": "LUNCH",
  "eatenAt": "2026-08-13T12:30:00+09:00",
  "goal": "WEIGHT_LOSS",
  "memo": "밥은 반 공기 정도 먹었고 소스는 조금 남겼습니다."
}
```

### 필드 규칙

| 필드 | 규칙 |
|---|---|
| `mealType` | `BREAKFAST`, `LUNCH`, `DINNER`, `SNACK` 중 하나 |
| `eatenAt` | 사용자 시간대를 포함한 ISO-8601 |
| `goal` | 요청에서 받거나 기존 사용자 프로필에서 조회 |
| `memo` | 선택값, 500자 이하 |
| `X-Request-Id` | UUID, 중복 요청 방지를 위해 사용자별 고유값 |

인증된 사용자 ID는 요청 본문에서 받지 않고 인증 객체에서 가져온다.

## 6.2 정상 응답 예시

```json
{
  "analysisId": "b85d5c4e-c113-4f1e-a4ce-fd174a522344",
  "status": "COMPLETED",
  "mealType": "LUNCH",
  "eatenAt": "2026-08-13T12:30:00+09:00",
  "imageUrl": "https://cdn.example.com/meals/...jpg",
  "imageQuality": {
    "score": 0.91,
    "isSufficient": true,
    "issues": []
  },
  "foods": [
    {
      "name": "제육볶음",
      "category": "MAIN_DISH",
      "cookingMethod": "STIR_FRIED",
      "portionDescription": "약 1인분",
      "estimatedWeightGrams": {
        "min": 150,
        "max": 220
      },
      "estimatedCaloriesKcal": {
        "min": 350,
        "max": 520
      },
      "confidence": 0.82,
      "visibleEvidence": [
        "양념된 돼지고기와 채소가 함께 보임"
      ],
      "uncertainties": [
        "조리에 사용된 기름과 설탕의 양을 확인할 수 없음"
      ]
    }
  ],
  "totalNutrition": {
    "caloriesKcal": { "min": 650, "max": 900 },
    "carbohydratesGrams": { "min": 75, "max": 110 },
    "proteinGrams": { "min": 28, "max": 45 },
    "fatGrams": { "min": 18, "max": 35 },
    "sodiumLevel": "HIGH"
  },
  "evaluation": {
    "balanceScore": 67,
    "summary": "단백질은 충분할 가능성이 있지만 밥과 양념으로 탄수화물과 나트륨이 높을 수 있습니다.",
    "positivePoints": [
      "고기 반찬으로 단백질을 섭취할 수 있습니다."
    ],
    "cautionPoints": [
      "양념과 국물로 나트륨 섭취가 높아질 수 있습니다."
    ],
    "nextAction": "다음 식사에서는 채소와 수분을 충분히 섭취하고 짠 음식은 줄이는 편이 좋습니다."
  },
  "overallConfidence": 0.79,
  "needsUserConfirmation": true,
  "confirmationQuestions": [
    "밥은 실제로 반 공기 정도였나요?",
    "고기 양념을 대부분 섭취했나요?"
  ],
  "disclaimer": "사진을 바탕으로 한 추정치이며 의료적 진단이나 정확한 영양 측정을 대신하지 않습니다."
}
```

## 6.3 재촬영 필요 응답

사진이 너무 어둡거나 음식이 명확하게 보이지 않아도 API 오류로 처리하지 않는다. 분석 리소스는 정상 생성하되 상태를 `NEEDS_RETAKE`로 반환한다.

```json
{
  "analysisId": "b85d5c4e-c113-4f1e-a4ce-fd174a522344",
  "status": "NEEDS_RETAKE",
  "imageQuality": {
    "score": 0.28,
    "isSufficient": false,
    "issues": [
      "사진이 어둡습니다.",
      "음식 일부가 프레임 밖에 있습니다."
    ]
  },
  "message": "전체 음식이 잘 보이도록 밝은 곳에서 다시 촬영해 주세요."
}
```

---

## 7. 이미지 업로드 및 최적화 규칙

## 7.1 입력 정책

### MVP 권장 형식

- JPEG/JPG
- PNG

### 선택 지원

- WebP: 서버에 검증된 ImageIO 플러그인이 있을 때만 지원
- HEIC/HEIF: 모바일 또는 프론트에서 JPEG로 변환 후 업로드 권장

Java 기본 `ImageIO`만으로 모든 모바일 이미지 형식을 처리할 수 있다고 가정하지 않는다.

### 제한값

```yaml
meal-image:
  max-upload-bytes: 10485760       # 10MB
  max-pixel-count: 40000000        # 4천만 픽셀, 압축 폭탄 방어
  min-short-side: 320
  target-long-side: 1280
  jpeg-quality: 0.85
  optimized-max-bytes: 2097152     # 2MB
```

## 7.2 검증 순서

파일 확장자나 클라이언트가 보낸 MIME 타입만 신뢰하지 않는다.

```text
1. MultipartFile null 및 empty 검사
2. 업로드 바이트 크기 검사
3. 파일 시그니처와 실제 디코딩 가능 여부 검사
4. 이미지 가로·세로 크기 확인
5. 전체 픽셀 수 제한 확인
6. 최소 해상도 확인
7. 지원 형식 확인
8. EXIF 방향 읽기
9. 안전하게 디코딩
```

## 7.3 최적화 순서

```text
1. EXIF orientation에 따라 회전 또는 반전
2. 알파 채널이 있으면 흰 배경에 합성
3. 색상 공간을 sRGB로 정규화
4. 긴 변이 1280px를 넘는 경우에만 비율 유지 축소
5. 확대는 하지 않음
6. JPEG 품질 0.85로 다시 인코딩
7. 다시 인코딩하여 EXIF, GPS, 기기 정보 제거
8. 결과가 2MB를 넘으면 품질을 단계적으로 낮춤
9. 그래도 2MB를 넘으면 긴 변을 1152px 또는 1024px로 한 번 더 축소
10. 최종 byte[], 폭, 높이, MIME, SHA-256 해시 반환
```

### 품질 조정 기준

```text
1차: 1280px / JPEG 0.85
2차: 1280px / JPEG 0.80
3차: 1280px / JPEG 0.75
4차: 1152px / JPEG 0.80
5차: 1024px / JPEG 0.80
```

무한 반복 압축을 구현하지 않는다.

## 7.4 최적화 결과 객체

```java
public record OptimizedImage(
        byte[] bytes,
        String mimeType,
        int width,
        int height,
        long sizeBytes,
        String sha256
) {
}
```

`byte[]`의 내용을 로그에 출력하거나 DB에 Base64 문자열로 저장하지 않는다.

---

## 8. OpenAI 연동 설정

## 8.1 모델 및 요청 기준

```yaml
openai:
  model: gpt-5.6-terra
  reasoning-effort: low
  image-detail: high
  max-output-tokens: 1800
  timeout-seconds: 45
  max-retries: 2
  store: false
  prompt-version: meal-analysis-v1
```

### 설정 이유

- `gpt-5.6-terra`: 이미지 이해와 식단 설명 품질, 비용의 균형
- `reasoning.effort: low`: 일반적인 한 끼 분석에서 비용과 응답 시간 절감
- `detail: high`: 음식 종류와 반찬 구성을 식별할 수 있는 수준을 확보하면서 원본 이미지 토큰 사용을 피함
- 긴 변 1280px: 일반적인 음식 사진 분석에 필요한 시각 정보를 유지하면서 입력 비용과 지연을 통제
- `max_output_tokens: 1800`: 구조화 결과에 필요한 여유를 주되 과도한 출력을 제한
- `store: false`: 식사 이미지와 건강 관련 맥락의 불필요한 저장 최소화

GPT-5.6 계열에서 `detail`을 생략하거나 `auto`를 사용하면 원본 크기 처리와 동일하게 동작할 수 있으므로 반드시 `high`를 명시한다.

## 8.2 Java SDK 사용 원칙

- 공식 `com.openai:openai-java` 의존성을 직접 사용한다.
- 구형 또는 EOL된 Spring Boot 전용 OpenAI 스타터를 추가하지 않는다.
- `OpenAIClient`를 Spring Bean으로 직접 등록한다.
- API 키는 `OPENAI_API_KEY` 환경 변수 또는 Secret Manager에서 주입한다.
- Responses API를 사용한다.
- Structured Outputs를 사용하여 결과를 Java 클래스에 매핑한다.

### Gradle 의존성 예시

버전은 프로젝트 적용 시점의 안정 버전을 확인한다.

```gradle
dependencies {
    implementation("com.openai:openai-java:${openAiJavaVersion}")
    implementation("net.coobird:thumbnailator:${thumbnailatorVersion}")
    implementation("com.drewnoakes:metadata-extractor:${metadataExtractorVersion}")
}
```

2026-08-13 기준 OpenAI 공식 Java SDK 문서에는 `openai-java:4.50.0`이 안내되어 있다. 기존 프로젝트의 의존성 충돌을 확인한 뒤 버전을 고정한다.

## 8.3 OpenAIClient Bean 예시

아래 코드는 구조 예시이며, 실제 SDK 버전의 메서드 시그니처를 확인해 컴파일되도록 조정한다.

```java
@Configuration
@EnableConfigurationProperties(OpenAiProperties.class)
public class OpenAiConfig {

    @Bean
    public OpenAIClient openAIClient(OpenAiProperties properties) {
        return OpenAIOkHttpClient.builder()
                .apiKey(properties.apiKey())
                .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                .maxRetries(properties.maxRetries())
                .build();
    }
}
```

## 8.4 이미지 전달 방식

MVP에서는 최적화된 이미지를 Base64 data URL로 요청에 포함한다.

```text
data:image/jpeg;base64,{BASE64_DATA}
```

주의사항은 다음과 같다.

- Base64 문자열을 로그에 출력하지 않는다.
- Base64 문자열을 DB에 저장하지 않는다.
- 요청이 끝난 뒤 필요 이상의 참조를 유지하지 않는다.
- 이미지 MIME과 data URL prefix를 일치시킨다.
- 원본 이미지를 보내지 않고 최적화된 바이트만 보낸다.

---

## 9. Structured Outputs 설계

## 9.1 최상위 응답 구조

```java
public class MealAiAnalysisResult {
    public ImageQuality imageQuality;
    public List<FoodItemResult> foods;
    public NutritionEstimate totalNutrition;
    public DietEvaluation evaluation;
    public double overallConfidence;
    public boolean needsUserConfirmation;
    public List<String> confirmationQuestions;
    public List<String> globalUncertainties;
}
```

### 이미지 품질

```java
public class ImageQuality {
    public double score;
    public boolean sufficient;
    public List<String> issues;
    public String retakeGuide;
}
```

### 음식 항목

```java
public class FoodItemResult {
    public String name;
    public String category;
    public String cookingMethod;
    public String portionDescription;
    public NumberRange estimatedWeightGrams;
    public NumberRange estimatedCaloriesKcal;
    public double confidence;
    public List<String> visibleEvidence;
    public List<String> uncertainties;
}
```

### 범위 객체

```java
public class NumberRange {
    public double min;
    public double max;
}
```

### 전체 영양 추정

```java
public class NutritionEstimate {
    public NumberRange caloriesKcal;
    public NumberRange carbohydratesGrams;
    public NumberRange proteinGrams;
    public NumberRange fatGrams;
    public String sodiumLevel;
    public String fiberLevel;
}
```

### 식단 평가

```java
public class DietEvaluation {
    public int balanceScore;
    public String summary;
    public List<String> positivePoints;
    public List<String> cautionPoints;
    public String nextAction;
}
```

## 9.2 스키마 작성 규칙

- 최상위 응답은 반드시 별도 클래스 하나로 감싼다.
- `List<구체클래스>`처럼 제네릭 타입을 필드에 명확히 선언한다.
- `Map<String, Object>`와 임의 JSON 구조를 사용하지 않는다.
- 재귀 구조를 사용하지 않는다.
- 중첩 깊이를 불필요하게 늘리지 않는다.
- 모든 수치에는 단위를 이름에 포함한다.
- nullable 필드는 최소화한다.
- 열거 가능한 값은 enum 또는 제한된 문자열로 만든다.
- 민감 정보가 포함될 수 있으므로 역직렬화 실패 시 원문 JSON 전체를 로그에 남기지 않는다.

---

## 10. 프롬프트 설계

## 10.1 시스템 또는 개발자 지침

다음 의미가 유지되도록 프롬프트를 구성한다.

```text
당신은 음식 사진을 분석하여 일반적인 식단 정보를 제공하는 시각 분석 도우미입니다.

규칙:
1. 사진에서 실제로 보이는 정보와 사용자가 제공한 설명만 사용합니다.
2. 음식명, 조리 방식, 양, 열량, 영양소는 확정값이 아니라 합리적인 범위로 추정합니다.
3. 사진만으로 확인할 수 없는 기름, 설탕, 소금, 소스, 내부 재료는 불확실성으로 명시합니다.
4. 음식의 정확한 중량이나 열량을 단정하지 않습니다.
5. 사진 품질이 부족하면 수치를 억지로 생성하지 말고 재촬영이 필요하다고 판단합니다.
6. 알레르기 성분은 가능성만 표시하며 안전하다고 보장하지 않습니다.
7. 질병을 진단하거나 치료를 지시하지 않습니다.
8. 극단적인 절식, 구토, 약물 사용 등 위험한 체중 감량 행동을 권장하지 않습니다.
9. 사용자의 목표에 맞춰 한 끼의 장점, 주의점, 다음 식사의 보완 방향을 간결하게 설명합니다.
10. 지정된 Structured Output 스키마 이외의 텍스트를 출력하지 않습니다.
11. 사용자에게 보이는 문장은 한국어 존댓말로 작성합니다.
```

## 10.2 요청 컨텍스트

모델에 넘길 정보는 필요한 최소한으로 제한한다.

```text
식사 유형: LUNCH
식사 시각: 2026-08-13T12:30:00+09:00
사용자 목표: WEIGHT_LOSS
사용자 메모: 밥은 반 공기 정도 먹었고 소스는 조금 남겼습니다.

요청:
- 사진에서 구분 가능한 음식별로 분석합니다.
- 각 음식의 양과 열량은 최소값과 최대값 범위로 제공합니다.
- 사진에서 확인되지 않는 요소는 uncertainties에 기록합니다.
- 전체 식단의 균형과 사용자 목표 기준의 장점 및 주의점을 설명합니다.
- 확인이 필요한 사항은 최대 3개의 질문으로 작성합니다.
```

### 모델에 보내지 말아야 할 정보

- 사용자 이름
- 이메일
- 전화번호
- 주소
- 주민등록번호
- 원본 인증 토큰
- 불필요한 진료 기록
- 시스템 내부 ID 원문

개별 사용자 서비스를 운영한다면 내부 사용자 ID를 직접 보내지 말고, 필요한 경우 서버 비밀값을 사용해 안정적으로 해시한 식별자를 `safety_identifier`로 사용한다.

---

## 11. 분석 결과 검증 및 정규화

LLM이 Structured Output을 반환했다고 해서 그대로 저장하거나 사용자에게 노출하지 않는다.

## 11.1 필수 검증

```text
- foods가 null인지 확인
- imageQuality.score가 0.0~1.0인지 확인
- overallConfidence가 0.0~1.0인지 확인
- balanceScore가 0~100인지 확인
- 모든 범위에서 min <= max인지 확인
- 음수 열량, 음수 중량, 음수 영양소 제거
- 지나치게 큰 값 검출
- confirmationQuestions가 3개를 넘으면 3개로 제한
- 문자열 길이 제한
- HTML 또는 스크립트 문자열 제거 또는 이스케이프
- 사진 품질이 부족한데 영양 수치가 생성된 경우 수치를 사용자에게 노출하지 않음
```

## 11.2 권장 상한 검증

한 장의 일반적인 한 끼 사진 기준으로 비정상값을 탐지하기 위한 안전장치다. 실제 정책은 테스트 데이터를 통해 조정한다.

```text
개별 음식 중량: 0~3000g
개별 음식 열량: 0~5000kcal
전체 열량: 0~8000kcal
탄수화물·단백질·지방: 각각 0~1000g
```

상한을 넘었다고 자동으로 올바른 값으로 바꾸지 않는다. 결과를 `REVIEW_REQUIRED` 또는 실패로 처리하고 원인을 기록한다.

## 11.3 일관성 검증

- 개별 음식 열량 합계와 전체 열량 범위가 크게 모순되지 않는지 확인한다.
- 사진에서 음식이 확인되지 않으면 `NEEDS_RETAKE`로 처리한다.
- `imageQuality.sufficient=false`이면 분석 점수와 영양 수치를 확정 결과처럼 노출하지 않는다.
- 모델이 확정적인 의료 표현을 반환하면 안전한 안내 문구로 교체한다.

---

## 12. 서비스 오케스트레이션

`MealAnalysisService`가 전체 흐름을 조정한다.

```java
public MealAnalysisResponse analyze(
        UUID requestId,
        Long userId,
        MultipartFile image,
        MealAnalysisRequest request
) {
    // 1. 동일 사용자의 requestId 중복 여부 확인
    // 2. 이미지 검증 및 최적화
    // 3. 사용자 식단 목표 등 필요한 컨텍스트 조회
    // 4. REQUESTED 상태 저장 - 짧은 트랜잭션
    // 5. OpenAI 호출 - 트랜잭션 밖
    // 6. Structured Output 검증 및 정규화
    // 7. 최적화 이미지 저장
    // 8. COMPLETED 또는 NEEDS_RETAKE 업데이트 - 짧은 트랜잭션
    // 9. API 응답 변환
}
```

### 중복 요청 처리

- `(user_id, request_id)`에 유니크 제약을 둔다.
- 같은 요청 ID의 완료 결과가 있으면 기존 결과를 반환한다.
- 같은 요청 ID가 `REQUESTED` 또는 `PROCESSING`이면 중복 OpenAI 호출을 시작하지 않는다.
- 클라이언트가 재시도할 때 새로운 요청 ID를 임의로 만들지 않도록 API 사용법을 문서화한다.

---

## 13. 저장 구조

## 13.1 이미지 저장

권장 방식은 다음과 같다.

```text
최적화된 JPEG 파일 → S3 또는 MinIO
DB → object key, URL, 해시, 크기, 해상도만 저장
```

### 저장하지 않을 값

- Base64 문자열
- OpenAI API 키
- 원본 스마트폰 사진의 EXIF 메타데이터
- 사용자 인증 토큰

원본 사진 저장이 서비스에 필요하지 않다면 최적화 완료 후 즉시 폐기한다.

## 13.2 `meal_analysis` 테이블 예시

기존 프로젝트의 ID 정책과 DB 문법에 맞게 수정한다.

```sql
CREATE TABLE meal_analysis (
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL,
    request_id          UUID NOT NULL,
    meal_type           VARCHAR(20) NOT NULL,
    eaten_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    status              VARCHAR(30) NOT NULL,
    goal_snapshot       VARCHAR(30),
    user_memo           VARCHAR(500),

    image_object_key    VARCHAR(500),
    image_sha256        VARCHAR(64),
    image_width         INTEGER,
    image_height        INTEGER,
    image_size_bytes    BIGINT,

    model_name          VARCHAR(100),
    prompt_version      VARCHAR(100),
    provider_response_id VARCHAR(200),
    result_json         JSONB,

    total_calories_min  NUMERIC(10, 2),
    total_calories_max  NUMERIC(10, 2),
    balance_score       INTEGER,
    overall_confidence  NUMERIC(5, 4),

    input_tokens        BIGINT,
    output_tokens       BIGINT,
    cached_input_tokens BIGINT,
    latency_ms          BIGINT,

    error_code          VARCHAR(100),
    error_message_safe  VARCHAR(500),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,

    CONSTRAINT uq_meal_analysis_user_request
        UNIQUE (user_id, request_id)
);
```

MySQL을 사용한다면 `UUID`, `JSONB`, `TIMESTAMP WITH TIME ZONE`을 기존 프로젝트 표준 타입으로 변경한다.

### JSON과 정규화 기준

MVP에서는 전체 구조화 결과를 `result_json`에 저장하고, 목록 조회에 필요한 핵심 값만 별도 컬럼에 둔다.

음식별 검색, 통계, 추천 기능이 실제로 필요해질 때 `meal_food_item` 테이블을 추가한다. 초기부터 불필요하게 모든 필드를 정규화하지 않는다.

---

## 14. 상태값

```java
public enum MealAnalysisStatus {
    REQUESTED,
    PROCESSING,
    COMPLETED,
    NEEDS_RETAKE,
    REVIEW_REQUIRED,
    FAILED
}
```

| 상태 | 의미 |
|---|---|
| `REQUESTED` | 분석 요청 레코드 생성 완료 |
| `PROCESSING` | OpenAI 분석 진행 중 |
| `COMPLETED` | 정상 분석 및 저장 완료 |
| `NEEDS_RETAKE` | 사진 품질 부족 또는 음식 판별 불가 |
| `REVIEW_REQUIRED` | 값의 모순 또는 비정상 범위로 자동 확정 불가 |
| `FAILED` | 외부 API, 저장소, 내부 처리 실패 |

---

## 15. 예외와 HTTP 상태 코드

| 상황 | HTTP | 내부 코드 | 처리 |
|---|---:|---|---|
| 이미지 part 누락 | 400 | `MEAL_IMAGE_REQUIRED` | 즉시 거절 |
| 빈 파일 | 400 | `MEAL_IMAGE_EMPTY` | 즉시 거절 |
| 10MB 초과 | 413 | `MEAL_IMAGE_TOO_LARGE` | 업로드 거절 |
| 지원하지 않는 형식 | 415 | `MEAL_IMAGE_UNSUPPORTED_FORMAT` | JPEG 변환 안내 |
| 해상도 또는 픽셀 수 정책 위반 | 422 | `MEAL_IMAGE_INVALID_DIMENSION` | 재촬영 또는 변환 안내 |
| 음식이 아닌 사진 | 201 | 상태 `NEEDS_RETAKE` | 정상 리소스로 반환 |
| OpenAI 429 | 503 또는 429 | `AI_RATE_LIMITED` | 제한된 재시도 후 안내 |
| OpenAI 타임아웃 | 504 | `AI_TIMEOUT` | FAILED 저장 |
| OpenAI 인증 오류 | 500 | `AI_CONFIGURATION_ERROR` | 사용자에게 내부 오류만 노출 |
| 구조화 응답 변환 실패 | 502 | `AI_INVALID_RESPONSE` | 1회 제한 재시도 가능 |
| 이미지 저장 실패 | 500 | `IMAGE_STORAGE_FAILED` | FAILED 저장 및 정리 |
| 동일 requestId 완료 | 200 | 없음 | 기존 결과 반환 |
| 동일 requestId 처리 중 | 409 또는 202 | `ANALYSIS_IN_PROGRESS` | 기존 분석 ID 반환 |

사용자 응답에는 OpenAI 원문 오류나 API 키 관련 내용을 포함하지 않는다.

---

## 16. 재시도와 타임아웃

### 기본 정책

```text
OpenAI 호출 타임아웃: 45초
최대 재시도: 2회
구조화 출력 변환 실패 재시도: 최대 1회
전체 사용자 요청당 OpenAI 호출 상한: 3회
```

### 재시도 대상

- 네트워크 연결 오류
- HTTP 408
- HTTP 429
- HTTP 5xx

### 재시도하지 않는 오류

- HTTP 400
- HTTP 401
- HTTP 403
- 잘못된 모델명
- 잘못된 스키마
- 지원하지 않는 이미지

재시도는 지수 백오프와 작은 지터를 사용한다. 무한 재시도나 사용자 요청 스레드를 수분 동안 점유하는 구현은 금지한다.

구조화 응답이 출력 제한 때문에 잘린 경우 한 번만 다음 방식으로 재시도한다.

```text
- 같은 최적화 이미지를 재사용
- 프롬프트를 더 간결하게 유지
- 목록 항목의 최대 개수를 제한
- 필요하면 max_output_tokens를 소폭 상향
```

---

## 17. 보안과 개인정보

- OpenAI API 키는 서버에서만 사용한다.
- 클라이언트 앱에 API 키를 전달하지 않는다.
- 이미지와 Base64를 로그로 남기지 않는다.
- 사용자 메모 전문을 INFO 로그에 남기지 않는다.
- EXIF, GPS, 기기 메타데이터를 제거한다.
- 저장 이미지 접근은 비공개 버킷과 서명 URL을 기본으로 한다.
- 분석 결과 조회 시 반드시 소유권을 검증한다.
- 원본 이미지 보존 기간과 삭제 정책을 정의한다.
- 사용자 탈퇴 또는 삭제 요청 시 이미지와 분석 결과를 함께 삭제할 수 있어야 한다.
- 프롬프트에 불필요한 개인 정보와 의료 정보를 포함하지 않는다.
- 운영 로그에는 `requestId`, `analysisId`, 응답 시간, 오류 코드 정도만 남긴다.

### 알레르기와 의료 안전

- 사진만으로 알레르기 안전 여부를 판정하지 않는다.
- 모델이 `알레르기 성분 없음`처럼 단정하지 못하게 한다.
- 당뇨, 신장질환, 섭식장애 등 의료 맥락이 있으면 일반 정보임을 명확히 표시한다.
- 위험한 절식이나 약물 사용을 권장하지 않는다.
- 응급 또는 치료 판단이 필요한 경우 의료 전문가 상담 안내를 제공한다.

---

## 18. 관측성과 비용 기록

## 18.1 로그 필드

```text
requestId
analysisId
userHash 또는 내부 익명 식별자
modelName
promptVersion
providerResponseId
status
imageWidth
imageHeight
optimizedImageBytes
latencyMs
inputTokens
cachedInputTokens
outputTokens
retryCount
errorCode
```

기록하지 않을 값은 다음과 같다.

```text
이미지 Base64
원본 이미지 바이트
OpenAI API 키
Authorization 헤더
프롬프트 전체
민감한 사용자 메모 전체
모델 내부 추론
```

## 18.2 권장 메트릭

- `meal_analysis_requests_total`
- `meal_analysis_success_total`
- `meal_analysis_needs_retake_total`
- `meal_analysis_failures_total{error_code}`
- `meal_analysis_latency_ms`
- `meal_analysis_input_tokens_total`
- `meal_analysis_output_tokens_total`
- `meal_analysis_retry_total`
- `meal_image_optimized_bytes`

## 18.3 비용 계산용 값

요청별 사용량을 저장하면 다음 형태로 예상 비용을 계산할 수 있다.

```text
입력 비용 = input_tokens / 1,000,000 × 입력 단가
출력 비용 = output_tokens / 1,000,000 × 출력 단가
총비용 = 입력 비용 + 출력 비용
```

가격은 변경될 수 있으므로 코드에 고정하지 않고 운영 설정 또는 별도 가격 정책 테이블로 관리한다.

---

## 19. 테스트 계획

## 19.1 이미지 최적화 단위 테스트

- JPEG 정상 처리
- PNG 정상 처리 및 알파 채널 흰 배경 합성
- 빈 파일 거절
- MIME 위조 파일 거절
- 10MB 초과 거절
- 4천만 픽셀 초과 거절
- 최소 해상도 미달 거절
- 세로 사진 EXIF 회전 보정
- 가로 사진 EXIF 회전 보정
- 긴 변 1280px 이하 유지
- 원본이 1280px보다 작으면 확대하지 않음
- 종횡비 유지
- JPEG 결과 2MB 이하
- 메타데이터 제거 확인
- SHA-256 값 재현성 확인

## 19.2 결과 검증 단위 테스트

- `min > max`인 범위 거절
- 음수 열량 거절
- confidence 범위 초과 거절
- balanceScore 범위 초과 거절
- 확인 질문 3개 제한
- 이미지 품질 부족 시 `NEEDS_RETAKE`
- 전체 열량과 음식별 합계가 심하게 모순될 때 `REVIEW_REQUIRED`
- HTML과 스크립트 문자열 안전 처리

## 19.3 OpenAI Client 통합 테스트

실제 OpenAI API를 모든 테스트에서 호출하지 않는다.

- MockWebServer 또는 WireMock으로 Responses API 응답 모킹
- 정상 Structured Output 역직렬화
- 429 재시도
- 500 재시도
- 타임아웃 처리
- 401 비재시도
- 잘린 JSON 또는 잘못된 스키마 처리
- 사용량과 provider response ID 추출
- Base64와 API 키가 로그에 남지 않는지 확인

## 19.4 서비스 통합 테스트

- 중복 requestId에서 OpenAI 호출이 한 번만 발생하는지 확인
- 외부 호출 중 DB 트랜잭션을 오래 유지하지 않는지 확인
- 정상 완료 시 이미지와 결과가 연결되는지 확인
- OpenAI 실패 시 `FAILED` 상태가 저장되는지 확인
- 이미지 저장 실패 시 정리 로직 확인
- 다른 사용자의 분석 결과 조회 차단

## 19.5 E2E 테스트 이미지 유형

- 한식 한 상차림
- 단일 메뉴
- 샐러드
- 국물 음식
- 여러 반찬이 있는 식판
- 소스가 많은 음식
- 포장 음식
- 어두운 사진
- 흔들린 사진
- 음식 일부가 잘린 사진
- 음식이 아닌 사진
- 사람이 함께 찍힌 사진

### 품질 평가 데이터셋

초기에는 50~100장의 내부 검증 이미지를 준비한다.

각 이미지에 대해 사람이 다음 항목을 기록한다.

- 실제 음식명
- 대략적인 1인분 여부
- 알려진 경우 실제 중량
- 영양 DB 또는 제품 표시 기준 열량
- 사진 품질
- 모델이 반드시 표시해야 하는 불확실성

평가 지표는 다음과 같다.

- 주요 음식명 일치율
- 누락 음식 비율
- 잘못 추가한 음식 비율
- 열량 실제값이 추정 범위 안에 포함되는 비율
- 재촬영 필요 판단 정확도
- 사용자 확인 질문의 유용성
- 응답 시간
- 요청당 토큰과 비용

---

## 20. 단계별 구현 계획

## 단계 0. 기존 프로젝트 분석

### 작업

- 빌드 파일, 패키지, 인증, DB, 공통 응답, 예외 구조 확인
- 이미지 저장 모듈 존재 여부 확인
- 사용 가능한 사용자 식단 목표 정보 확인

### 완료 조건

- 새 프로젝트를 만들지 않음
- 기존 구조에 들어갈 정확한 패키지 위치 결정
- 변경 대상 파일 목록 작성

## 단계 1. 설정과 의존성 추가

### 작업

- 공식 `openai-java` 추가
- 이미지 리사이징 및 EXIF 처리 의존성 추가
- `OpenAiProperties`, `MealImageProperties` 작성
- `OpenAIClient` Bean 등록
- 환경 변수 기반 API 키 연결

### 완료 조건

- API 키 없이 애플리케이션이 민감값을 로그로 노출하지 않음
- 테스트 프로필에서는 실제 OpenAI 연결 없이 실행 가능
- 설정 클래스 단위 테스트 통과

## 단계 2. API 계약 작성

### 작업

- Multipart Controller 작성
- 요청 DTO와 Bean Validation 작성
- `X-Request-Id` 처리
- OpenAPI/Swagger 명세 작성

### 완료 조건

- 정상 multipart 요청 수신
- 누락, 잘못된 enum, 500자 초과 메모 검증
- 사용자 ID를 인증 객체에서 획득

## 단계 3. 이미지 검증 및 최적화

### 작업

- 실제 이미지 형식 확인
- 해상도 및 픽셀 제한
- EXIF 회전 보정
- 메타데이터 제거
- 1280px 리사이징
- JPEG 85% 압축
- 2MB 초과 시 단계적 재압축
- SHA-256 생성

### 완료 조건

- 테스트 이미지에서 방향과 비율 유지
- 최종 결과가 JPEG이고 2MB 이하
- 원본보다 작은 이미지는 확대하지 않음
- 위치정보 등 메타데이터가 제거됨

## 단계 4. OpenAI Structured Output DTO 작성

### 작업

- `MealAiAnalysisResult` 및 하위 클래스 작성
- enum과 수치 단위 정의
- SDK의 로컬 JSON Schema 검증 실행

### 완료 조건

- 스키마가 OpenAI Structured Outputs 제한을 통과
- 임의 `Map` 없이 타입 안전하게 역직렬화 가능

## 단계 5. 프롬프트 빌더 작성

### 작업

- 고정 시스템 지침 분리
- 사용자 목표, 식사 유형, 메모만 동적으로 조합
- 프롬프트 버전 상수화
- 최대 질문 수, 범위 추정, 의료 안전 규칙 포함

### 완료 조건

- 사용자 이름과 연락처가 프롬프트에 포함되지 않음
- 테스트에서 프롬프트 버전과 필수 규칙 확인

## 단계 6. OpenAI 분석 클라이언트 구현

### 작업

- 최적화 이미지를 Base64 data URL로 변환
- Responses API 요청 작성
- `gpt-5.6-terra` 지정
- `detail: high`
- `reasoning.effort: low`
- `store: false`
- Structured Output 클래스 지정
- provider response ID와 token usage 추출

### 완료 조건

- 모킹된 정상 응답을 Java 객체로 변환
- 타임아웃과 재시도 정책 동작
- Base64와 API 키가 로그에 남지 않음

## 단계 7. 결과 검증기 작성

### 작업

- 수치 범위 검증
- 사진 품질 검증
- 음식별 합계와 전체 값 일관성 확인
- `COMPLETED`, `NEEDS_RETAKE`, `REVIEW_REQUIRED` 결정

### 완료 조건

- 비정상 수치가 그대로 사용자에게 노출되지 않음
- 사진 품질 부족 시 재촬영 안내 반환

## 단계 8. DB와 이미지 저장 연동

### 작업

- `meal_analysis` 엔티티 및 Repository 작성
- `(userId, requestId)` 유니크 제약
- 기존 S3/MinIO 모듈 연결
- 최적화 이미지 object key 저장
- 결과 JSON과 핵심 컬럼 저장

### 완료 조건

- 정상 결과 조회 가능
- 중복 요청이 새 OpenAI 호출을 만들지 않음
- DB에 Base64가 저장되지 않음

## 단계 9. 오케스트레이션과 예외 처리

### 작업

- `MealAnalysisService` 흐름 연결
- 외부 호출을 트랜잭션 밖에서 실행
- 실패 상태 저장
- 공통 예외 응답 연결

### 완료 조건

- 성공, 재촬영, 외부 장애, 저장 장애 흐름 모두 테스트 통과
- OpenAI 오류 상세가 사용자에게 노출되지 않음

## 단계 10. 통합 테스트와 운영 준비

### 작업

- MockWebServer/WireMock 기반 통합 테스트
- Testcontainers 사용 여부를 기존 프로젝트 규칙에 맞게 결정
- 메트릭과 로그 추가
- Swagger 예시 추가
- 환경 변수와 배포 Secret 설정 문서화

### 완료 조건

- 전체 테스트 통과
- 빌드 및 정적 분석 통과
- 실제 샘플 이미지 최소 10장 수동 검증
- 요청당 지연 시간과 토큰 사용량 확인

---

## 21. 완료 기준 체크리스트

- [ ] 기존 Spring Boot 애플리케이션 내부에 구현됨
- [ ] FastAPI 또는 별도 MSA가 추가되지 않음
- [ ] `gpt-5.6-terra` Responses API 사용
- [ ] `reasoning.effort: low` 적용
- [ ] 이미지 `detail: high` 적용
- [ ] 긴 변 최대 1280px 적용
- [ ] JPEG 품질 85% 적용
- [ ] 최적화 이미지 2MB 이하 처리
- [ ] EXIF 방향 보정
- [ ] GPS와 메타데이터 제거
- [ ] Structured Outputs 사용
- [ ] 열량과 영양소를 범위로 출력
- [ ] 사진 품질과 불확실성 출력
- [ ] 알레르기 및 의료 판단을 단정하지 않음
- [ ] 외부 API 호출이 DB 장기 트랜잭션 밖에서 실행됨
- [ ] 사용자별 요청 중복 방지 구현
- [ ] Base64와 API 키를 저장하거나 로깅하지 않음
- [ ] 이미지 저장소에는 최적화 파일만 저장
- [ ] 토큰 사용량과 응답 시간 기록
- [ ] 정상, 재촬영, 장애 시나리오 테스트 통과

---

## 22. AI 코딩 도구에 전달할 최종 작업 지시문

아래 내용을 Codex, Cursor 또는 다른 AI 코딩 도구에 그대로 전달할 수 있다.

```text
현재 저장소의 기존 Spring Boot 애플리케이션에 음식 이미지 식단 분석 기능을 추가해 주세요.

중요 원칙:
- 새 Spring Boot 프로젝트를 만들지 마세요.
- FastAPI 서버나 별도 AI 마이크로서비스를 만들지 마세요.
- 기존 인증, 공통 응답, 예외 처리, DB, 파일 저장 구조를 우선 재사용하세요.
- 작업 전에 build.gradle 또는 pom.xml, 패키지 구조, 인증 방식, DB, 공통 예외 구조를 먼저 분석하세요.
- 기존 기능을 대규모로 리팩터링하지 말고 meal-analysis 기능에 필요한 범위만 수정하세요.

전체 흐름:
1. 사용자가 음식 사진 1장과 식사 정보를 multipart/form-data로 업로드합니다.
2. 서버에서 파일 형식, 크기, 해상도, 픽셀 수를 검증합니다.
3. EXIF 방향을 보정하고 GPS 및 기기 메타데이터를 제거합니다.
4. 비율을 유지한 채 긴 변을 최대 1280px로 축소합니다. 작은 이미지는 확대하지 않습니다.
5. JPEG 품질 85%로 압축하고 최종 크기를 2MB 이하로 맞춥니다.
6. 공식 OpenAI Java SDK와 Responses API를 사용해 gpt-5.6-terra로 분석합니다.
7. 이미지 detail은 high, reasoning effort는 low, store는 false로 설정합니다.
8. 최적화된 이미지를 Base64 data URL로 전달하되 Base64를 로그나 DB에 저장하지 않습니다.
9. Structured Outputs를 사용해 Java DTO로 응답을 받습니다.
10. 음식별 이름, 조리 방식, 양 범위, 열량 범위, 신뢰도, 보이는 근거, 불확실성을 반환합니다.
11. 전체 열량과 탄수화물·단백질·지방 범위, 식단 균형 점수, 장점, 주의점, 다음 식사 보완 방법을 반환합니다.
12. 사진 품질이 부족하면 숫자를 억지로 만들지 말고 NEEDS_RETAKE 상태와 재촬영 안내를 반환합니다.
13. 결과 수치 범위와 일관성을 서버에서 다시 검증합니다.
14. 최적화 이미지 파일은 기존 S3/MinIO 저장 모듈에 저장하고 DB에는 object key와 분석 결과만 저장합니다.
15. OpenAI 호출은 DB 트랜잭션 밖에서 수행합니다.
16. 사용자 ID와 X-Request-Id 조합으로 중복 분석 요청을 방지합니다.
17. API 키, Base64, 인증 토큰, 민감한 사용자 정보는 절대 로그에 남기지 않습니다.
18. 단위 테스트와 통합 테스트를 함께 작성합니다.

권장 API:
POST /api/v1/meal-analyses
- Header: Authorization, X-Request-Id
- Part image: 음식 이미지
- Part request: mealType, eatenAt, goal, memo

구현 순서:
1. 현재 프로젝트 구조 분석 및 변경 파일 계획 제시
2. 설정과 의존성
3. 요청·응답 DTO 및 Controller
4. 이미지 검증·최적화 Service와 단위 테스트
5. Structured Output DTO와 프롬프트 빌더
6. OpenAI MealVisionAnalyzer 구현과 모킹 테스트
7. 결과 검증기
8. Entity·Repository·이미지 저장 연동
9. MealAnalysisService 오케스트레이션
10. 예외 처리, 로그, 메트릭, Swagger
11. 전체 테스트 실행 및 오류 수정

코드 작성 규칙:
- OpenAI SDK 구체 타입은 infrastructure.openai 패키지에만 두세요.
- application 계층은 MealVisionAnalyzer 인터페이스에 의존하게 하세요.
- DTO에 Map<String, Object>를 사용하지 말고 구체 클래스를 사용하세요.
- 정확한 열량이라고 단정하지 말고 min/max 범위로 표현하세요.
- 알레르기 안전 여부나 의료적 판단을 확정하지 마세요.
- 역직렬화 오류에 민감한 원문 응답이 포함될 수 있으므로 전체 응답을 로그에 남기지 마세요.
- 각 단계가 끝날 때 컴파일과 테스트를 실행하고, 실패하면 다음 단계로 넘어가기 전에 수정하세요.

먼저 현재 저장소를 분석한 뒤, 실제 패키지와 기존 구조에 맞춘 변경 계획을 제시하고 구현을 시작하세요.
```

---

## 23. 향후 MSA 분리를 검토할 조건

현재는 Spring Boot 내부 모듈로 충분하다. 다음 조건이 실제로 발생할 때만 독립 서비스 분리를 검토한다.

- 음식 분석 요청량이 기존 API와 독립적으로 크게 증가함
- AI 분석만 별도 확장하거나 GPU를 사용해야 함
- Python 기반 자체 비전 모델을 지속적으로 운영함
- 분석 시간이 길어 메시지 큐와 워커가 필요함
- AI 팀과 백엔드 팀의 배포 주기가 완전히 분리됨
- 여러 서비스가 동일한 음식 분석 기능을 공통 사용함

분리 시에도 `MealVisionAnalyzer` 인터페이스를 유지하면, 내부 구현을 HTTP 또는 메시지 큐 클라이언트로 교체할 수 있다.

---

## 24. 정확도 고도화 방향

MVP에서는 Terra가 음식과 영양 범위를 함께 추정할 수 있다. 운영 정확도를 높이려면 다음 단계로 분리한다.

```text
Terra 이미지 분석
→ 음식명 후보와 양 범위 추출
→ 검증된 식품 영양성분 DB 매핑
→ 서버에서 영양 범위 계산
→ Terra가 사용자 목표에 맞는 설명 생성
```

이 구조는 모델이 기억에 의존해 정확한 숫자를 만들어내는 문제를 줄인다.

추가 고도화 후보는 다음과 같다.

- 사용자가 음식명을 수정하는 확인 화면
- 밥 반 공기, 접시 지름 등 사용자가 알려준 기준 정보 반영
- 동일 사용자의 이전 식사 기록을 요약한 하루 평가
- 영양 DB 기반 계산
- 사진 여러 장 분석
- Luna 1차 분류 후 Terra 조건부 호출
- 품질 평가 데이터셋을 이용한 프롬프트와 모델 비교

---

## 25. 참고 기준

이 문서는 다음 공식 자료를 기준으로 작성되었다.

- OpenAI API 모델 문서: GPT-5.6 Terra의 이미지 입력, Responses API, Structured Outputs 지원
- OpenAI Images and vision 가이드: 이미지 입력 방식, 지원 형식, `detail` 수준, GPT-5.6의 `auto` 및 `original` 처리 방식
- OpenAI Java SDK 공식 문서: Responses API, Structured Outputs, 직접 `OpenAIClient` Bean 구성 방식

모델 가격, SDK 버전, API 세부 타입은 변경될 수 있으므로 실제 구현 시 공식 문서를 다시 확인한다.
