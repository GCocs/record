document.addEventListener('DOMContentLoaded', () => {
    const statusDot = document.getElementById('statusDot');
    const connectionState = document.getElementById('connectionState');
    const connectionMessage = document.getElementById('connectionMessage');
    const accessTokenStatus = document.getElementById('accessTokenStatus');
    const apiUrl = document.getElementById('apiUrl');
    const refreshStatusButton = document.getElementById('refreshStatusButton');
    const pushTestForm = document.getElementById('pushTestForm');
    const testTitle = document.getElementById('testTitle');
    const testBody = document.getElementById('testBody');
    const sendButton = document.getElementById('sendPushButton');
    const sendResult = document.getElementById('sendResult');
    const sendResultTitle = document.getElementById('sendResultTitle');
    const sendResultMessage = document.getElementById('sendResultMessage');

    let configured = false;
    let sending = false;

    function updateSendButton() {
        sendButton.disabled = !configured
            || sending
            || !testTitle.value.trim()
            || !testBody.value.trim();
    }

    function showSendResult(type, title, message) {
        sendResult.className = `send-result ${type}`;
        sendResultTitle.textContent = title;
        sendResultMessage.textContent = message;
        sendResult.hidden = false;
    }

    function applyStatus(status) {
        configured = status.configured;
        statusDot.className = `status-dot ${configured ? 'connected' : 'disconnected'}`;
        connectionState.textContent = configured ? 'Pushbullet 설정 완료' : 'Pushbullet 설정 필요';
        connectionMessage.textContent = status.message;
        accessTokenStatus.textContent = configured ? '설정됨' : '미설정';
        apiUrl.textContent = status.apiUrl || '-';
        updateSendButton();
    }

    async function loadConnectionStatus() {
        statusDot.className = 'status-dot loading';
        refreshStatusButton.disabled = true;

        try {
            const response = await fetch('/api/v1/pushbullet/status');
            const result = await response.json();

            if (!response.ok) {
                throw new Error(result.message || '설정 상태 조회에 실패했습니다.');
            }

            applyStatus(result);
        } catch (error) {
            configured = false;
            statusDot.className = 'status-dot disconnected';
            connectionState.textContent = '상태 확인 실패';
            connectionMessage.textContent = error.message;
            accessTokenStatus.textContent = '-';
            updateSendButton();
        } finally {
            refreshStatusButton.disabled = false;
        }
    }

    pushTestForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        const title = testTitle.value.trim();
        const body = testBody.value.trim();

        if (!configured || !title || !body) return;

        sending = true;
        updateSendButton();
        sendButton.textContent = '휴대폰으로 발송 중...';
        sendResult.hidden = true;

        try {
            const response = await fetch('/api/v1/pushbullet/pushes/test', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ title, body })
            });
            const result = await response.json();

            if (!response.ok) {
                throw new Error(result.message || '푸시 발송에 실패했습니다.');
            }

            showSendResult(
                'success',
                '발송 성공',
                `${result.message} (Push ID: ${result.pushId})`
            );
        } catch (error) {
            showSendResult('error', '발송 실패', error.message);
        } finally {
            sending = false;
            sendButton.textContent = '테스트 푸시 보내기';
            updateSendButton();
        }
    });

    testTitle.addEventListener('input', updateSendButton);
    testBody.addEventListener('input', updateSendButton);
    refreshStatusButton.addEventListener('click', loadConnectionStatus);

    loadConnectionStatus();
});
