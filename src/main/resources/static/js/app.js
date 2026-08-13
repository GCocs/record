document.addEventListener('DOMContentLoaded', () => {
    const calendarDays = document.getElementById('calendarDays');
    const selectedDateText = document.getElementById('selectedDateText');
    const recordForm = document.getElementById('recordForm');
    const deleteRecordButton = document.getElementById('deleteRecordButton');
    const llmCard = document.getElementById('llmCard');
    const llmFeedback = document.getElementById('llmFeedback');

    let currentDate = new Date();
    let selectedDate = new Date();
    let selectedRecordId = null;
    let monthlyData = {}; // 서버에서 받아온 이번 달 데이터를 저장할 객체

    function formatDate(date) {
        const y = date.getFullYear();
        const m = String(date.getMonth() + 1).padStart(2, '0');
        const d = String(date.getDate()).padStart(2, '0');
        return `${y}-${m}-${d}`;
    }

    // 서버에서 월별 데이터 조회 (추가된 기능!)
    async function fetchMonthlyData(year, month) {
        const yearMonth = `${year}-${String(month + 1).padStart(2, '0')}`;
        try {
            const response = await fetch(`/api/v1/records?yearMonth=${yearMonth}`);
            const data = await response.json();
            
            monthlyData = {};
            data.forEach(record => {
                monthlyData[record.recordDate] = record;
            });
            drawCalendarGrid(year, month);
        } catch (error) {
            console.error("데이터 로딩 실패:", error);
            drawCalendarGrid(year, month);
        }
    }

    function drawCalendarGrid(year, month) {
        calendarDays.innerHTML = '';
        document.getElementById('currentMonth').innerText = `${year}년 ${month + 1}월`;

        if (selectedDate.getFullYear() !== year
                || selectedDate.getMonth() !== month) {
            selectedDate = new Date(year, month, 1);
        }

        const today = new Date();
        const firstDayIndex = new Date(year, month, 1).getDay();
        const lastDay = new Date(year, month + 1, 0).getDate();

        // 빈 칸 채우기
        for (let i = 0; i < firstDayIndex; i++) {
            const emptyCell = document.createElement('div');
            emptyCell.classList.add('day-cell', 'empty'); 
            calendarDays.appendChild(emptyCell);
        }

        // 날짜 및 데이터 채우기
        for (let i = 1; i <= lastDay; i++) {
            const dayCell = document.createElement('div');
            dayCell.classList.add('day-cell');
            
            const cellDateStr = `${year}-${String(month + 1).padStart(2, '0')}-${String(i).padStart(2, '0')}`;
            const record = monthlyData[cellDateStr];

            // 기록이 있으면 체중 표시
            if (record) {
                dayCell.innerHTML = `<strong>${i}</strong><br><span class="weight-text">${record.weight}kg</span>`;
            } else {
                dayCell.innerHTML = `<strong>${i}</strong>`;
            }

            if (i === today.getDate() && month === today.getMonth() && year === today.getFullYear()) {
                dayCell.classList.add('today');
            }

            if (i === selectedDate.getDate() && month === selectedDate.getMonth() && year === selectedDate.getFullYear()) {
                dayCell.classList.add('selected');
                updateFormWithRecord(record, cellDateStr); // 선택된 날짜의 데이터 폼에 채우기
            }

            dayCell.addEventListener('click', () => {
                document.querySelectorAll('.day-cell').forEach(cell => cell.classList.remove('selected'));
                dayCell.classList.add('selected');
                
                selectedDate = new Date(year, month, i);
                updateFormWithRecord(monthlyData[cellDateStr], cellDateStr);
            });

            calendarDays.appendChild(dayCell);
        }
    }

    function updateFormWithRecord(record, dateStr) {
        selectedDateText.innerText = `${dateStr} 기록`;
        llmCard.style.display = 'none';
        selectedRecordId = record ? record.id : null;
        deleteRecordButton.hidden = !record;
        deleteRecordButton.disabled = false;

        if (record) {
            document.getElementById('weight').value = record.weight;
            document.getElementById('sleepCondition').value = record.sleepCondition;
            document.getElementById('mealAmount').value = record.mealAmount;
            document.getElementById('activityLevel').value = record.activityLevel;
            if(record.aiFeedback) {
                llmCard.style.display = 'block';
                llmFeedback.innerHTML = `<p>${record.aiFeedback}</p>`;
            }
        } else {
            recordForm.reset();
        }
    }

    // 초기 달력 렌더링 시 API 호출
    fetchMonthlyData(currentDate.getFullYear(), currentDate.getMonth());

    document.getElementById('prevMonth').addEventListener('click', () => {
        currentDate.setMonth(currentDate.getMonth() - 1);
        fetchMonthlyData(currentDate.getFullYear(), currentDate.getMonth());
    });

    document.getElementById('nextMonth').addEventListener('click', () => {
        currentDate.setMonth(currentDate.getMonth() + 1);
        fetchMonthlyData(currentDate.getFullYear(), currentDate.getMonth());
    });

    // 폼 제출 (저장 -> 코칭 요청 2단계 처리)
    recordForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        
        const requestData = {
            recordDate: formatDate(selectedDate),
            weight: parseFloat(document.getElementById('weight').value),
            sleepCondition: parseInt(document.getElementById('sleepCondition').value),
            mealAmount: document.getElementById('mealAmount').value,
            activityLevel: document.getElementById('activityLevel').value
        };

        const submitBtn = e.target.querySelector('button[type="submit"]');
        const originalText = submitBtn.innerText;
        submitBtn.innerText = '저장 및 분석 중... 🤖';
        submitBtn.disabled = true;

        try {
            // 1. 데이터 저장 API
            const saveRes = await fetch('/api/v1/records', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(requestData)
            });
            const saveResult = await saveRes.json();

            if (!saveRes.ok) {
                throw new Error(saveResult.message || '기록 저장에 실패했습니다.');
            }
            
            // 2. LLM 코칭 요청 API
            const coachRes = await fetch('/api/v1/coaching/generate', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ recordId: saveResult.recordId })
            });
            const coachResult = await coachRes.json();

            // 성공 시 UI 업데이트
            llmCard.style.display = 'block';
            llmFeedback.innerHTML = `<p>${coachResult.feedback}</p>`;
            
            // 달력 데이터 갱신
            fetchMonthlyData(currentDate.getFullYear(), currentDate.getMonth());

        } catch (error) {
            console.error('Error:', error);
            alert(error.message || '오류가 발생했습니다.');
        } finally {
            submitBtn.innerText = originalText;
            submitBtn.disabled = false;
        }
    });

    deleteRecordButton.addEventListener('click', async () => {
        if (selectedRecordId === null) return;

        const selectedDateString = formatDate(selectedDate);
        const confirmed = window.confirm(
            `${selectedDateString} 기록을 삭제할까요? 삭제한 기록은 복구할 수 없습니다.`
        );
        if (!confirmed) return;

        deleteRecordButton.disabled = true;
        deleteRecordButton.innerText = '삭제 중...';

        try {
            const response = await fetch(
                `/api/v1/records/${selectedRecordId}`,
                { method: 'DELETE' }
            );

            if (response.status === 404) {
                throw new Error('이미 삭제되었거나 존재하지 않는 기록입니다.');
            }
            if (!response.ok) {
                throw new Error('기록 삭제에 실패했습니다.');
            }

            delete monthlyData[selectedDateString];
            selectedRecordId = null;
            recordForm.reset();
            llmCard.style.display = 'none';
            deleteRecordButton.hidden = true;
            drawCalendarGrid(
                currentDate.getFullYear(),
                currentDate.getMonth()
            );
            alert('기록을 삭제했습니다.');
        } catch (error) {
            console.error('Delete error:', error);
            alert(error.message);
            deleteRecordButton.disabled = false;
        } finally {
            deleteRecordButton.innerText = '기록 삭제';
        }
    });
});
