document.addEventListener('DOMContentLoaded', () => {
    let currentDate = new Date();
    let weightChart = null; 
    let currentMode = 'monthly'; // 'monthly' 또는 'yearly'

    const btnMonthly = document.getElementById('btnMonthly');
    const btnYearly = document.getElementById('btnYearly');
    const currentTimeText = document.getElementById('currentTimeText');
    const chartTitle = document.getElementById('chartTitle');

    // --- 뷰 렌더러 ---
    function renderView() {
        const year = currentDate.getFullYear();
        const month = currentDate.getMonth();

        if (currentMode === 'monthly') {
            currentTimeText.innerText = `${year}년 ${month + 1}월`;
            chartTitle.innerText = '일별 체중 변화 (월간)';
            const yearMonth = `${year}-${String(month + 1).padStart(2, '0')}`;
            fetchMonthlyData(yearMonth);
            fetchSummary('/api/v1/coaching/monthly', { yearMonth: yearMonth });
        } else {
            currentTimeText.innerText = `${year}년`;
            chartTitle.innerText = '월 평균 체중 변화 (연간)';
            fetchYearlyData(year);
            fetchSummary('/api/v1/coaching/yearly', { year: year });
        }
    }

    // --- 데이터 패치 ---
    async function fetchMonthlyData(yearMonth) {
        const res = await fetch(`/api/v1/records?yearMonth=${yearMonth}`);
        const data = await res.json();
        data.sort((a, b) => new Date(a.recordDate) - new Date(b.recordDate));
        
        const labels = data.map(r => r.recordDate.substring(8) + '일');
        const weights = data.map(r => r.weight);
        drawChart(labels, weights);
    }

    async function fetchYearlyData(year) {
        const res = await fetch(`/api/v1/records/yearly?year=${year}`);
        const data = await res.json();
        
        // 연간 데이터는 '월별 평균'으로 가공
        const monthSums = Array(12).fill(0);
        const monthCounts = Array(12).fill(0);

        data.forEach(record => {
            const mIndex = new Date(record.recordDate).getMonth();
            monthSums[mIndex] += record.weight;
            monthCounts[mIndex] += 1;
        });

        const labels = ['1월', '2월', '3월', '4월', '5월', '6월', '7월', '8월', '9월', '10월', '11월', '12월'];
        const weights = monthCounts.map((count, i) => count > 0 ? (monthSums[i] / count).toFixed(1) : null);
        
        drawChart(labels, weights);
    }

    // --- 차트 그리기 ---
    function drawChart(labels, data) {
        const ctx = document.getElementById('weightChart').getContext('2d');
        if (weightChart) weightChart.destroy();

        weightChart = new Chart(ctx, {
            type: 'line',
            data: {
                labels: labels,
                datasets: [{
                    label: '몸무게 (kg)',
                    data: data,
                    borderColor: '#4caf50',
                    backgroundColor: 'rgba(76, 175, 80, 0.2)',
                    borderWidth: 2,
                    tension: 0.3,
                    fill: true,
                    spanGaps: true // 데이터가 없는(null) 구간을 연결해서 그려줌
                }]
            },
            options: { responsive: true }
        });
    }

    // --- LLM 요약 패치 ---
    async function fetchSummary(url, bodyData) {
        const feedbackDiv = document.getElementById('reportFeedback');
        feedbackDiv.innerHTML = "데이터를 분석 중입니다... 🤖";
        try {
            const res = await fetch(url, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(bodyData)
            });
            const result = await res.json();
            feedbackDiv.innerHTML = result.summary;
        } catch (e) {
            feedbackDiv.innerHTML = "분석 실패.";
        }
    }

    // --- 이벤트 리스너 ---
    btnMonthly.addEventListener('click', () => {
        currentMode = 'monthly';
        btnMonthly.style.background = '#4caf50'; btnMonthly.style.color = 'white';
        btnYearly.style.background = 'white'; btnYearly.style.color = '#4caf50';
        renderView();
    });

    btnYearly.addEventListener('click', () => {
        currentMode = 'yearly';
        btnYearly.style.background = '#4caf50'; btnYearly.style.color = 'white';
        btnMonthly.style.background = 'white'; btnMonthly.style.color = '#4caf50';
        renderView();
    });

    document.getElementById('prevTime').addEventListener('click', () => {
        if (currentMode === 'monthly') currentDate.setMonth(currentDate.getMonth() - 1);
        else currentDate.setFullYear(currentDate.getFullYear() - 1);
        renderView();
    });

    document.getElementById('nextTime').addEventListener('click', () => {
        if (currentMode === 'monthly') currentDate.setMonth(currentDate.getMonth() + 1);
        else currentDate.setFullYear(currentDate.getFullYear() + 1);
        renderView();
    });

    renderView(); // 초기 실행
});
