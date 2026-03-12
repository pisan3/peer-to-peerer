let stompClient = null;

function connectWebSocket() {
    const socket = new SockJS('/ws');
    stompClient = Stomp.over(socket);
    stompClient.debug = null; // suppress debug logs

    stompClient.connect({}, function () {
        stompClient.subscribe('/topic/scan-progress', function (message) {
            const status = JSON.parse(message.body);
            handleScanStatus(status);
        });
    }, function (error) {
        console.error('WebSocket error:', error);
        setTimeout(connectWebSocket, 3000);
    });
}

function handleScanStatus(status) {
    const progressSection = document.getElementById('progressSection');
    const progressFill = document.getElementById('progressFill');
    const progressLabel = document.getElementById('progressLabel');
    const statusText = document.getElementById('statusText');

    progressSection.style.display = 'block';
    progressFill.style.width = status.progress + '%';
    progressLabel.textContent = status.message;

    if (status.device) {
        addOrUpdateDeviceCard(status.device);
    }

    switch (status.phase) {
        case 'complete':
            statusText.textContent = status.message;
            setButtonState(false);
            break;
        case 'cancelled':
            statusText.textContent = 'Scan cancelled';
            setButtonState(false);
            break;
        case 'error':
            statusText.textContent = 'Error: ' + status.message;
            setButtonState(false);
            break;
        default:
            statusText.textContent = status.phase + '...';
    }
}

function addOrUpdateDeviceCard(device) {
    const grid = document.getElementById('resultsGrid');
    const cardId = 'device-' + device.ip.replace(/\./g, '-');
    let card = document.getElementById(cardId);

    if (!card) {
        card = document.createElement('div');
        card.className = 'device-card';
        card.id = cardId;
        grid.appendChild(card);
    }

    let portsHtml = '';
    if (device.openPorts && device.openPorts.length > 0) {
        portsHtml = '<div class="ports-label">Open Ports</div><div class="port-badges">';
        device.openPorts.forEach(function (p) {
            portsHtml += '<span class="port-badge open">' + p.port + ' ' + p.serviceName + '</span>';
        });
        portsHtml += '</div>';
    } else {
        portsHtml = '<p class="no-ports">No open ports detected</p>';
    }

    card.innerHTML =
        '<div class="device-ip">' + escapeHtml(device.ip) + '</div>' +
        '<div class="device-meta">' +
            '<span><span class="meta-label">Hostname:</span> ' + escapeHtml(device.hostname || '—') + '</span>' +
            '<span><span class="meta-label">MAC:</span> ' + escapeHtml(device.macAddress || '—') + '</span>' +
            '<span><span class="meta-label">Latency:</span> ' + device.latencyMs + ' ms</span>' +
        '</div>' +
        portsHtml;
}

function startScan() {
    document.getElementById('resultsGrid').innerHTML = '';
    setButtonState(true);
    document.getElementById('statusText').textContent = 'Starting...';

    fetch('/api/scan/start', { method: 'POST' })
        .then(function (res) {
            if (res.status === 409) {
                document.getElementById('statusText').textContent = 'Scan already in progress';
                setButtonState(true);
            }
            return res.json();
        })
        .catch(function (err) {
            document.getElementById('statusText').textContent = 'Failed to start scan';
            setButtonState(false);
        });
}

function stopScan() {
    fetch('/api/scan/stop', { method: 'POST' })
        .then(function (res) { return res.json(); })
        .catch(function () {});
}

function setButtonState(scanning) {
    document.getElementById('startBtn').disabled = scanning;
    document.getElementById('stopBtn').disabled = !scanning;
}

function escapeHtml(text) {
    const div = document.createElement('div');
    div.appendChild(document.createTextNode(text));
    return div.innerHTML;
}

// Connect on load
connectWebSocket();
