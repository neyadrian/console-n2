const updateButton = document.getElementById("refresh-metrics");
const statusLine = document.getElementById("last-update");
const alertSsh = document.getElementById("ssh-alerta");
const statusHttp = document.getElementById("http-status");
const serviceIds = ["apache2", "vsftpd", "postfix", "dovecot", "ssh"];
const statusLabels = { active: "Ativo", inactive: "Inativo", failed: "Falha" };

function createChart(id, series, percent) {
    if (typeof Chart === "undefined") return null;
    return new Chart(document.getElementById(id), {
        type: "line",
        data: {
            labels: [],
            datasets: series.map(([label, color, fill]) => ({
                label,
                data: [],
                borderColor: color,
                backgroundColor: fill,
                borderWidth: 2,
                pointRadius: 2,
                tension: 0.3,
                fill: true
            }))
        },
        options: {
            animation: false,
            responsive: true,
            maintainAspectRatio: false,
            scales: {
                x: { grid: { display: false }, display: percent, ticks: { color: "#9cacc0", maxRotation: 0 } },
                y: { min: 0, max: percent ? 100 : undefined, grid: { color: "#273649" }, ticks: { color: "#9cacc0" } }
            },
            plugins: { legend: { display: percent, labels: { color: "#edf3fa" } } }
        }
    });
}

const resourcesChart = createChart("recursosChart", [
    ["CPU (%)", "#62e4c3", "#62e4c31f"],
    ["Memória (%)", "#8bb9ff", "#8bb9ff1f"]
], true);
const latencyChart = createChart("latenciaChart", [["Latência (ms)", "#a8a6ff", "#a8a6ff1f"]], false);

function appendSample(chart, timestamp, values) {
    if (!chart || chart.data.labels.at(-1) === timestamp) return;
    chart.data.labels.push(timestamp);
    chart.data.datasets.forEach((dataset, index) => dataset.data.push(values[index]));
    if (chart.data.labels.length > 15) {
        chart.data.labels.shift();
        chart.data.datasets.forEach(dataset => dataset.data.shift());
    }
    chart.update();
}

function updateService(id, state) {
    const badge = document.getElementById("status-" + id);
    badge.className = "status";
    if (Object.hasOwn(statusLabels, state)) badge.classList.add(state);
    badge.textContent = statusLabels[state] || "Desconhecido";
}

let lastValid = null;
let missed = 0;
let timer;

function reportSshFailure() {
    missed += 1;
    serviceIds.forEach(id => updateService(id, null));
    if (missed < 3) return;
    alertSsh.classList.remove("d-none");
    statusLine.textContent = lastValid ? "Última coleta válida " + lastValid + " · desatualizada" : "Métricas SSH indisponíveis";
}

function updatePanel(data) {
    if (data.sshOk) {
        missed = 0;
        lastValid = data.timestamp;
        statusLine.textContent = "Última coleta válida " + lastValid;
        alertSsh.classList.add("d-none");
        for (const [id, value] of Object.entries({
            "srv-hostname": data.hostname, "val-cpu": data.cpu, "val-ram": data.ram,
            "val-disk": data.disk, "val-uptime": data.uptime, "val-ram-detalhes": data.ramDetails
        })) {
            document.getElementById(id).textContent = value || "—";
        }
        const percentages = [parseFloat(data.cpu), parseFloat(data.ram)];
        if (percentages.every(Number.isFinite)) appendSample(resourcesChart, lastValid, percentages);
        serviceIds.forEach(id => updateService(id, data.services?.[id]));
    } else {
        reportSshFailure();
    }
    statusHttp.textContent = data.httpStatus || "—";
    const httpOk = data.httpStatus >= 200 && data.httpStatus < 400;
    statusHttp.className = httpOk ? "status active" : "status";
    document.getElementById("http-latency").textContent = data.httpStatus ? data.httpLatency + " ms" : "—";
    document.getElementById("http-alerta").classList.toggle("d-none", !data.timestamp || httpOk);
    if (data.httpStatus) appendSample(latencyChart, data.timestamp, [data.httpLatency]);
}

async function poll(force = false) {
    clearTimeout(timer);
    updateButton.disabled = true;
    const started = Date.now();
    try {
        const url = force ? updateButton.dataset.url + "?force=true" : updateButton.dataset.url;
        const response = await fetch(url, { signal: AbortSignal.timeout(force ? 8000 : 4500) });
        if (response.redirected) {
            window.location.assign(response.url);
            return;
        }
        if (!response.ok) throw new Error("Falha na consulta de métricas");
        updatePanel(await response.json());
    } catch {
        reportSshFailure();
    } finally {
        updateButton.disabled = false;
        timer = setTimeout(poll, Math.max(0, 5000 - (Date.now() - started)));
    }
}

updateButton.addEventListener("click", () => poll(true));
poll();
