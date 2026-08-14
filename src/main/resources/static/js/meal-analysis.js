document.addEventListener('DOMContentLoaded', () => {
    const form = document.getElementById('mealAnalysisForm');
    const imageInput = document.getElementById('mealImage');
    const dropZone = document.getElementById('dropZone');
    const uploadPrompt = document.getElementById('uploadPrompt');
    const previewWrap = document.getElementById('previewWrap');
    const imagePreview = document.getElementById('imagePreview');
    const changeImageButton = document.getElementById('changeImageButton');
    const eatenAtInput = document.getElementById('eatenAt');
    const analyzeButton = document.getElementById('analyzeButton');
    const formError = document.getElementById('formError');
    const resultPanel = document.getElementById('resultPanel');
    const emptyResult = document.getElementById('emptyResult');
    const loadingResult = document.getElementById('loadingResult');
    const analysisResult = document.getElementById('analysisResult');
    const completedContent = document.getElementById('completedContent');
    const retakeBox = document.getElementById('retakeBox');

    let selectedFile = null;
    let previewUrl = null;
    let requestId = createRequestId();

    eatenAtInput.value = toDateTimeLocal(new Date());

    dropZone.addEventListener('click', (event) => {
        if (event.target.closest('button')) return;
        imageInput.click();
    });

    dropZone.addEventListener('keydown', (event) => {
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            imageInput.click();
        }
    });

    changeImageButton.addEventListener('click', (event) => {
        event.stopPropagation();
        imageInput.click();
    });

    imageInput.addEventListener('change', () => {
        if (imageInput.files.length > 0) {
            selectFile(imageInput.files[0]);
        }
    });

    ['dragenter', 'dragover'].forEach(eventName => {
        dropZone.addEventListener(eventName, event => {
            event.preventDefault();
            dropZone.classList.add('dragover');
        });
    });

    ['dragleave', 'drop'].forEach(eventName => {
        dropZone.addEventListener(eventName, event => {
            event.preventDefault();
            dropZone.classList.remove('dragover');
        });
    });

    dropZone.addEventListener('drop', event => {
        const file = event.dataTransfer.files[0];
        if (file) selectFile(file);
    });

    form.addEventListener('submit', async event => {
        event.preventDefault();
        hideError();

        if (!selectedFile) {
            showError('분석할 음식 사진을 선택해 주세요.');
            return;
        }
        if (!form.reportValidity()) return;

        setLoading(true);
        try {
            const response = await requestAnalysis();
            renderResult(response);
        } catch (error) {
            showError(error.message || '식단 분석 중 오류가 발생했습니다.');
            showEmptyResult();
        } finally {
            setLoading(false, false);
        }
    });

    document.getElementById('newAnalysisButton').addEventListener('click', () => {
        selectedFile = null;
        imageInput.value = '';
        revokePreview();
        uploadPrompt.hidden = false;
        previewWrap.hidden = true;
        dropZone.classList.remove('has-image');
        dropZone.setAttribute('aria-label', '음식 사진 선택');
        form.reset();
        eatenAtInput.value = toDateTimeLocal(new Date());
        requestId = createRequestId();
        hideError();
        showEmptyResult();
        dropZone.scrollIntoView({ behavior: 'smooth', block: 'center' });
    });

    function selectFile(file) {
        const allowedTypes = ['image/jpeg', 'image/png'];
        if (!allowedTypes.includes(file.type)) {
            showError('JPEG 또는 PNG 이미지만 등록할 수 있습니다.');
            return;
        }
        if (file.size > 10 * 1024 * 1024) {
            showError('이미지는 10MB 이하로 등록해 주세요.');
            return;
        }

        selectedFile = file;
        requestId = createRequestId();
        revokePreview();
        previewUrl = URL.createObjectURL(file);
        imagePreview.src = previewUrl;
        uploadPrompt.hidden = true;
        previewWrap.hidden = false;
        dropZone.classList.add('has-image');
        dropZone.setAttribute('aria-label', '선택한 음식 사진 변경');
        hideError();
    }

    async function requestAnalysis() {
        const request = {
            mealType: document.getElementById('mealType').value,
            eatenAt: toOffsetIso(eatenAtInput.value),
            goal: document.getElementById('dietGoal').value,
            memo: document.getElementById('mealMemo').value.trim() || null
        };
        const body = new FormData();
        body.append('image', selectedFile);
        body.append('request', new Blob(
            [JSON.stringify(request)],
            { type: 'application/json' }
        ));

        const response = await fetch('/api/v1/meal-analyses', {
            method: 'POST',
            headers: { 'X-Request-Id': requestId },
            body
        });
        const payload = await readJson(response);
        if (!response.ok) {
            throw new Error(payload.message || '식단 분석을 완료하지 못했습니다.');
        }
        return payload;
    }

    async function readJson(response) {
        try {
            return await response.json();
        } catch (_) {
            return {};
        }
    }

    function setLoading(loading, resetPanel = true) {
        analyzeButton.disabled = loading;
        analyzeButton.querySelector('.button-label').textContent = loading
            ? '사진을 분석하고 있어요...'
            : 'AI로 식단 분석하기';

        if (loading && resetPanel) {
            resultPanel.classList.remove('empty');
            emptyResult.hidden = true;
            analysisResult.hidden = true;
            loadingResult.hidden = false;
        }
    }

    function showEmptyResult() {
        resultPanel.classList.add('empty');
        emptyResult.hidden = false;
        loadingResult.hidden = true;
        analysisResult.hidden = true;
    }

    function renderResult(data) {
        resultPanel.classList.remove('empty');
        emptyResult.hidden = true;
        loadingResult.hidden = true;
        analysisResult.hidden = false;

        const warning = data.status !== 'COMPLETED';
        const status = document.getElementById('resultStatus');
        status.textContent = statusLabel(data.status);
        status.classList.toggle('warning', warning);

        const confidence = data.overallConfidence;
        document.getElementById('confidenceText').textContent =
            Number.isFinite(confidence)
                ? `CONFIDENCE ${Math.round(confidence * 100)}%`
                : '';
        document.getElementById('resultImage').src = data.imageUrl || previewUrl;
        document.getElementById('qualityScore').textContent = data.imageQuality
            ? `IMAGE QUALITY ${Math.round(data.imageQuality.score * 100)}%`
            : '';
        document.getElementById('disclaimer').textContent = data.disclaimer || '';

        if (warning) {
            completedContent.hidden = true;
            retakeBox.hidden = false;
            document.getElementById('retakeMessage').textContent = data.message ||
                '분석 결과를 자동으로 확정하지 못했습니다.';
            renderList(
                document.getElementById('qualityIssues'),
                data.imageQuality?.issues || []
            );
            return;
        }

        retakeBox.hidden = true;
        completedContent.hidden = false;
        renderNutrition(data.totalNutrition, data.evaluation);
        renderEvaluation(data.evaluation);
        renderFoods(data.foods || []);
        renderOptionalList(
            'uncertaintySection',
            'uncertaintyList',
            data.globalUncertainties || []
        );
        renderOptionalList(
            'questionSection',
            'confirmationQuestions',
            data.confirmationQuestions || []
        );
    }

    function renderNutrition(nutrition, evaluation) {
        document.getElementById('calorieRange').textContent = rangeText(
            nutrition?.caloriesKcal
        );
        document.getElementById('balanceScore').textContent =
            evaluation?.balanceScore ?? '-';
        document.getElementById('carbRange').textContent = unitRange(
            nutrition?.carbohydratesGrams,
            'g'
        );
        document.getElementById('proteinRange').textContent = unitRange(
            nutrition?.proteinGrams,
            'g'
        );
        document.getElementById('fatRange').textContent = unitRange(
            nutrition?.fatGrams,
            'g'
        );
        document.getElementById('sodiumLevel').textContent = levelLabel(
            nutrition?.sodiumLevel
        );
    }

    function renderEvaluation(evaluation) {
        document.getElementById('evaluationSummary').textContent =
            evaluation?.summary || '식단 평가를 확인하지 못했습니다.';
        document.getElementById('nextAction').textContent =
            evaluation?.nextAction || '';
        renderList(
            document.getElementById('positivePoints'),
            evaluation?.positivePoints || []
        );
        renderList(
            document.getElementById('cautionPoints'),
            evaluation?.cautionPoints || []
        );
    }

    function renderFoods(foods) {
        const foodList = document.getElementById('foodList');
        foodList.replaceChildren();
        foods.forEach(food => {
            const item = document.createElement('article');
            item.className = 'food-item';

            const titleRow = element('div', 'food-title-row');
            titleRow.append(
                textElement('h3', food.name || '이름 미확인'),
                textElement('span', `${Math.round((food.confidence || 0) * 100)}%`)
            );

            const meta = textElement(
                'p',
                [food.category, food.cookingMethod, food.portionDescription]
                    .filter(Boolean)
                    .join(' · '),
                'food-meta'
            );

            const ranges = element('div', 'food-range-row');
            ranges.append(
                rangeBlock('추정 중량', unitRange(food.estimatedWeightGrams, 'g')),
                rangeBlock('추정 열량', `${rangeText(food.estimatedCaloriesKcal)} kcal`)
            );

            item.append(titleRow, meta, ranges);
            const evidence = (food.visibleEvidence || []).join(' · ');
            const uncertainty = (food.uncertainties || []).join(' · ');
            if (evidence) {
                item.append(textElement('p', `보이는 근거: ${evidence}`, 'food-notes'));
            }
            if (uncertainty) {
                item.append(textElement('p', `불확실성: ${uncertainty}`, 'food-notes'));
            }
            foodList.append(item);
        });
    }

    function rangeBlock(label, value) {
        const block = document.createElement('div');
        block.append(textElement('span', label), textElement('strong', value));
        return block;
    }

    function renderOptionalList(sectionId, listId, values) {
        const section = document.getElementById(sectionId);
        section.hidden = values.length === 0;
        renderList(document.getElementById(listId), values);
    }

    function renderList(list, values) {
        list.replaceChildren();
        values.forEach(value => list.append(textElement('li', value)));
    }

    function textElement(tagName, text, className) {
        const node = document.createElement(tagName);
        node.textContent = text;
        if (className) node.className = className;
        return node;
    }

    function element(tagName, className) {
        const node = document.createElement(tagName);
        node.className = className;
        return node;
    }

    function rangeText(range) {
        if (!range || !Number.isFinite(range.min) || !Number.isFinite(range.max)) {
            return '-';
        }
        return `${formatNumber(range.min)}–${formatNumber(range.max)}`;
    }

    function unitRange(range, unit) {
        const value = rangeText(range);
        return value === '-' ? value : `${value}${unit}`;
    }

    function formatNumber(value) {
        return Number.isInteger(value)
            ? String(value)
            : value.toFixed(1);
    }

    function levelLabel(level) {
        return ({ LOW: '낮음', MEDIUM: '보통', HIGH: '높음' })[level] || level || '-';
    }

    function statusLabel(status) {
        return ({
            COMPLETED: '분석 완료',
            NEEDS_RETAKE: '재촬영 필요',
            REVIEW_REQUIRED: '확인 필요'
        })[status] || status;
    }

    function showError(message) {
        formError.textContent = message;
        formError.hidden = false;
    }

    function hideError() {
        formError.hidden = true;
        formError.textContent = '';
    }

    function toDateTimeLocal(date) {
        const shifted = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
        return shifted.toISOString().slice(0, 16);
    }

    function toOffsetIso(localValue) {
        const date = new Date(localValue);
        const offsetMinutes = -date.getTimezoneOffset();
        const sign = offsetMinutes >= 0 ? '+' : '-';
        const hours = String(Math.floor(Math.abs(offsetMinutes) / 60)).padStart(2, '0');
        const minutes = String(Math.abs(offsetMinutes) % 60).padStart(2, '0');
        return `${localValue}:00${sign}${hours}:${minutes}`;
    }

    function createRequestId() {
        if (crypto.randomUUID) return crypto.randomUUID();
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, char => {
            const random = Math.random() * 16 | 0;
            const value = char === 'x' ? random : (random & 0x3 | 0x8);
            return value.toString(16);
        });
    }

    function revokePreview() {
        if (previewUrl) {
            URL.revokeObjectURL(previewUrl);
            previewUrl = null;
        }
    }
});
