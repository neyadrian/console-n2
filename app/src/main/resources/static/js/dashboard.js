// Visão geral: consulta /api/monitor a cada ciclo do backend e marca os dados como
// desatualizados quando a última coleta válida tem mais de 3 ciclos.
const $ = id => document.getElementById(id);
const btn = $("refresh-metrics");
const SERVICES = ["apache2", "vsftpd", "postfix", "dovecot", "ssh", "bind9", "kea-dhcp4-server"];
const STATE_TEXT = { active: "ativo", inactive: "inativo", failed: "falha", transition: "em transição", unknown: "desconhecido" };
const MAX_POINTS = 30;
const STALE_CYCLES = 3;

let interval = 4000;
let browserMisses = 0;
let lastSample = null;
let lastData = null;
let receivedAt = 0; // relógio do navegador quando lastData chegou (evita depender do relógio do cliente)
let timer;

const hora = ms => ms ? new Date(ms).toLocaleTimeString("pt-BR") : "—";
const num = (v, d = 1) => Number(v).toLocaleString("pt-BR", { minimumFractionDigits: d, maximumFractionDigits: d });
const gib = mb => num(mb / 1024, 1);

function duracao(seg) {
    const d = Math.floor(seg / 86400), h = Math.floor(seg % 86400 / 3600), m = Math.floor(seg % 3600 / 60);
    if (d) return `${d} d ${h} h`;
    if (h) return `${h} h ${m} min`;
    return `${m} min`;
}

function chart(id, series, yMax) {
    if (typeof Chart === "undefined") return null;
    return new Chart($(id), {
        type: "line",
        data: { labels: [], datasets: series.map(([label, color]) => ({ label, data: [], borderColor: color, borderWidth: 1.5, pointRadius: 0, tension: 0, fill: false })) },
        options: {
            animation: false, responsive: true, maintainAspectRatio: false,
            interaction: { mode: "index", intersect: false },
            scales: {
                x: { display: false },
                y: { min: 0, max: yMax, grid: { color: "#2b3035" }, border: { display: false }, ticks: { color: "#8d959e", font: { size: 11 }, maxTicksLimit: 5 } }
            },
            plugins: { legend: { display: false }, tooltip: { displayColors: false } }
        }
    });
}

const cpuRam = chart("recursosChart", [["CPU %", "#6ea8fe"], ["Memória %", "#c9a0ff"]], 100);
const latChart = chart("latenciaChart", [["ms", "#8d959e"]], undefined);

function push(c, label, values) {
    if (!c || c.data.labels.at(-1) === label) return;
    c.data.labels.push(label);
    c.data.datasets.forEach((ds, i) => ds.data.push(values[i]));
    if (c.data.labels.length > MAX_POINTS) {
        c.data.labels.shift();
        c.data.datasets.forEach(ds => ds.data.shift());
    }
    c.update();
}

function meter(id, pct) {
    const el = $(id);
    el.style.width = Math.min(100, Math.max(0, pct)) + "%";
    el.className = pct >= 90 ? "crit" : pct >= 75 ? "high" : "";
}

function setStatus(el, state, text) {
    el.className = "status " + (state || "");
    el.textContent = text;
}

function render(data) {
    interval = data.intervaloMs || interval;
    const age = data.ultimaColetaValida ? data.agora - data.ultimaColetaValida : Infinity;
    const stale = age > interval * STALE_CYCLES || browserMisses >= STALE_CYCLES;

    $("source").textContent = `Fonte: ${data.fonte} · coleta a cada ${interval / 1000} s · última levou ${data.duracaoMs} ms`;

    if (data.ultimaColetaValida) {
        $("srv-hostname").textContent = data.hostname;
        $("val-cpu").innerHTML = `${num(data.cpuPct)}<small>%</small>`;
        $("val-ram").innerHTML = `${num(data.ramPct)}<small>%</small>`;
        $("val-disk").innerHTML = `${num(data.discoPct)}<small>%</small>`;
        $("val-uptime").textContent = duracao(data.uptimeSeg);
        $("det-ram").textContent = `${gib(data.ramUsadaMb)} de ${gib(data.ramTotalMb)} GiB (sem cache)`;
        $("det-disk").textContent = `${gib(data.discoUsadoMb)} de ${gib(data.discoTotalMb)} GiB`;
        meter("bar-cpu", data.cpuPct);
        meter("bar-ram", data.ramPct);
        meter("bar-disk", data.discoPct);
        if (data.ultimaColetaValida !== lastSample) {
            lastSample = data.ultimaColetaValida;
            push(cpuRam, hora(lastSample), [data.cpuPct, data.ramPct]);
        }
    }

    // Serviços: "desconhecido" quando não há coleta recente.
    SERVICES.forEach(s => {
        const st = stale ? "unknown" : (data.services?.[s] || "unknown");
        setStatus($("status-" + s), st, STATE_TEXT[st] || st);
    });

    const http = data.http || {};
    const httpOk = http.status >= 200 && http.status < 400;
    if (http.status) {
        $("http-latency").innerHTML = `${http.latenciaMs}<small> ms</small>`;
        setStatus($("http-status"), httpOk ? "active" : "failed", `HTTP ${http.status}`);
        push(latChart, hora(http.medidoEm), [http.latenciaMs]);
    } else if (http.medidoEm) {
        $("http-latency").textContent = "sem resposta";
        setStatus($("http-status"), "failed", "sem conexão em 2 s");
    }
    $("http-when").textContent = http.medidoEm ? hora(http.medidoEm) : "";

    showFreshness(stale, data);
}

function showFreshness(stale, data) {
    const live = $("live-state");
    const banner = $("stale-banner");
    const last = data?.ultimaColetaValida;
    $("resources").classList.toggle("is-stale", stale);
    $("last-update").textContent = last ? "coleta " + hora(last) : "sem coleta válida";

    if (!stale && data?.sshOk) {
        setStatus(live, "active", "ao vivo");
        banner.classList.add("d-none");
        return;
    }
    if (!stale) {
        // Falhou há menos de 3 ciclos: mantém valores, avisa sem alarde.
        setStatus(live, "inactive", `falha na coleta (${data?.falhasConsecutivas || browserMisses}×)`);
        banner.classList.add("d-none");
        return;
    }
    setStatus(live, "failed", "desatualizado");
    const motivo = browserMisses >= STALE_CYCLES
        ? "o navegador não obteve resposta do console"
        : (data?.erro || "o servidor não respondeu à coleta");
    banner.textContent = last
        ? `Dados desatualizados: ${motivo}. Valores exibidos são da coleta de ${hora(last)}.`
        : `Sem dados do servidor: ${motivo}.`;
    banner.classList.remove("d-none");
}

async function poll(force = false) {
    clearTimeout(timer);
    btn.disabled = true;
    const started = Date.now();
    try {
        const url = btn.dataset.url + (force ? "?force=true" : "");
        const res = await fetch(url, { signal: AbortSignal.timeout(force ? 10000 : interval), headers: { Accept: "application/json" } });
        if (res.redirected || res.status === 401) {
            // Sessão expirada: volta ao login sem repetir ação.
            window.location.assign(btn.dataset.url.replace(/api\/monitor$/, "login"));
            return;
        }
        if (!res.ok) throw new Error("HTTP " + res.status);
        browserMisses = 0;
        const data = await res.json();
        receivedAt = Date.now();
        lastData = data;
        render(data);
    } catch {
        browserMisses++;
        if (lastData) render({ ...lastData, sshOk: false, agora: lastData.agora + (Date.now() - receivedAt) });
        else showFreshness(browserMisses >= STALE_CYCLES, null);
    } finally {
        btn.disabled = false;
        timer = setTimeout(poll, Math.max(500, interval - (Date.now() - started)));
    }
}

btn.addEventListener("click", () => poll(true));
poll();
