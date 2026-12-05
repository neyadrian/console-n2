package com.console.app.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coleta periódica do Debian.
 *
 * Um único comando por ciclo (uma sessão SSH): antes eram ~7 sessões a cada 3 s, o que bastava
 * para ocupar a única vCPU do servidor e distorcer a própria leitura de CPU.
 * A CPU é a diferença entre duas leituras de /proc/stat com 500 ms de intervalo.
 *
 * Se a coleta falhar, os últimos valores válidos são mantidos com o horário original;
 * o painel marca "desatualizado" após três ciclos sem resposta.
 */
@Service
public class DebianMetricsService {

    public static final long INTERVALO_MS = 4000;
    public static final List<String> SERVICOS = List.of(
            "apache2", "vsftpd", "postfix", "dovecot", "ssh", "bind9", "kea-dhcp4-server");

    private static final String SCRIPT = String.join("\n",
            "export LC_ALL=C",
            "head -1 /proc/stat; sleep 0.5; head -1 /proc/stat",
            "awk '/^MemTotal:/{t=$2} /^MemAvailable:/{a=$2} END{print \"MEM\",t,a}' /proc/meminfo",
            "df -P -B1M / | awk 'NR==2{print \"DISK\",$2,$3}'",
            "awk '{print \"UP\",int($1)}' /proc/uptime",
            "echo \"HOST $(hostname)\"",
            "for s in " + String.join(" ", SERVICOS) + "; do echo \"SVC $s $(systemctl is-active $s 2>/dev/null)\"; done");

    @Autowired
    private SshService sshService;

    @Value("${debian.server.ip:192.168.100.10}")
    private String debianIp;

    @Value("${debian.server.ssh.user:vboxuser}")
    private String sshUser;

    private volatile Map<String, Object> ultimaLeitura;   // último conjunto válido de métricas
    private volatile Map<String, String> ultimosEstados = Map.of();
    private volatile long ultimaColetaValida;
    private volatile long ultimaTentativa;
    private volatile long duracaoMs;
    private volatile int falhasConsecutivas;
    private volatile String ultimoErro;

    private volatile int httpStatus;
    private volatile long httpLatenciaMs;
    private volatile long httpMedidoEm;

    @Scheduled(fixedDelay = INTERVALO_MS, initialDelay = 1000)
    public void coletarMetricasPeriodicas() {
        executarColeta();
    }

    public Map<String, Object> getMetricsData() {
        return montarResposta();
    }

    public Map<String, Object> forcarAtualizacao() {
        executarColeta();
        return montarResposta();
    }

    private synchronized void executarColeta() {
        long inicio = System.currentTimeMillis();
        ultimaTentativa = inicio;
        try {
            String saida = sshService.executeCommand(SCRIPT);
            if (saida.startsWith("Erro SSH")) {
                throw new IllegalStateException("Sem conexão SSH com " + debianIp);
            }
            Map<String, String> estados = new LinkedHashMap<>();
            ultimaLeitura = interpretar(saida, estados);
            ultimosEstados = estados;
            ultimaColetaValida = System.currentTimeMillis();
            falhasConsecutivas = 0;
            ultimoErro = null;
        } catch (Exception e) {
            falhasConsecutivas++;
            ultimoErro = e.getMessage();
        }
        medirHttp();
        duracaoMs = System.currentTimeMillis() - inicio;
    }

    private Map<String, Object> interpretar(String saida, Map<String, String> estados) {
        Map<String, Object> m = new LinkedHashMap<>();
        long[] cpuA = null, cpuB = null;
        for (String linha : saida.split("\\R")) {
            String[] p = linha.trim().split("\\s+");
            if (p.length == 0) continue;
            switch (p[0]) {
                case "cpu" -> {
                    long[] v = lerCpu(p);
                    if (cpuA == null) cpuA = v; else cpuB = v;
                }
                case "MEM" -> {
                    long totalKb = Long.parseLong(p[1]);
                    long dispKb = Long.parseLong(p[2]);
                    long usadoKb = totalKb - dispKb;
                    m.put("ramTotalMb", totalKb / 1024);
                    m.put("ramUsadaMb", usadoKb / 1024);
                    m.put("ramPct", arred(100.0 * usadoKb / totalKb));
                }
                case "DISK" -> {
                    long total = Long.parseLong(p[1]);
                    long usado = Long.parseLong(p[2]);
                    m.put("discoTotalMb", total);
                    m.put("discoUsadoMb", usado);
                    m.put("discoPct", arred(100.0 * usado / total));
                }
                case "UP" -> m.put("uptimeSeg", Long.parseLong(p[1]));
                case "HOST" -> m.put("hostname", p.length > 1 ? p[1] : "");
                case "SVC" -> estados.put(p[1], normalizarEstado(p.length > 2 ? p[2] : ""));
                default -> { }
            }
        }
        if (cpuA == null || cpuB == null || !m.containsKey("ramPct")) {
            throw new IllegalStateException("Resposta incompleta do Debian");
        }
        long total = cpuB[0] - cpuA[0];
        long ocioso = cpuB[1] - cpuA[1];
        m.put("cpuPct", total > 0 ? arred(100.0 * (total - ocioso) / total) : 0.0);
        return m;
    }

    /** Retorna {total, ocioso} da linha agregada "cpu" de /proc/stat. */
    private static long[] lerCpu(String[] p) {
        long total = 0;
        for (int i = 1; i < Math.min(p.length, 9); i++) total += Long.parseLong(p[i]);
        long ocioso = Long.parseLong(p[4]) + Long.parseLong(p[5]);
        return new long[]{total, ocioso};
    }

    /** systemctl is-active: active, inactive, failed, activating, deactivating, reloading... */
    private static String normalizarEstado(String s) {
        return switch (s) {
            case "active", "reloading" -> "active";
            case "inactive" -> "inactive";
            case "failed" -> "failed";
            case "activating", "deactivating" -> "transition";
            default -> "unknown";
        };
    }

    private static double arred(double v) {
        return Math.round(v * 10) / 10.0;
    }

    /** Tempo de um GET / no Apache até o código de status (inclui conexão TCP). */
    private void medirHttp() {
        long inicio = System.nanoTime();
        int status = 0;
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create("http://" + debianIp + "/").toURL().openConnection();
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(2000);
            conn.setInstanceFollowRedirects(false);
            status = conn.getResponseCode();
            conn.disconnect();
        } catch (Exception ignored) {
        }
        httpStatus = status;
        httpLatenciaMs = status > 0 ? (System.nanoTime() - inicio) / 1_000_000 : 0;
        httpMedidoEm = System.currentTimeMillis();
    }

    private Map<String, Object> montarResposta() {
        Map<String, Object> r = new LinkedHashMap<>();
        boolean temDados = ultimaLeitura != null;
        boolean ok = temDados && falhasConsecutivas == 0;

        r.put("agora", System.currentTimeMillis());
        r.put("intervaloMs", INTERVALO_MS);
        r.put("fonte", "SSH " + sshUser + "@" + debianIp + " · /proc/stat, /proc/meminfo, df, systemctl");
        r.put("sshOk", ok);
        r.put("ultimaColetaValida", temDados ? ultimaColetaValida : null);
        r.put("ultimaTentativa", ultimaTentativa > 0 ? ultimaTentativa : null);
        r.put("falhasConsecutivas", falhasConsecutivas);
        r.put("duracaoMs", duracaoMs);
        r.put("erro", ultimoErro);
        if (temDados) r.putAll(ultimaLeitura);

        // Sem comunicação, o estado dos serviços é desconhecido (não significa parado).
        Map<String, String> servicos = new LinkedHashMap<>();
        for (String s : SERVICOS) servicos.put(s, ok ? ultimosEstados.getOrDefault(s, "unknown") : "unknown");
        r.put("services", servicos);
        r.put("servicosUltimoEstado", ultimosEstados);

        Map<String, Object> http = new LinkedHashMap<>();
        http.put("alvo", "http://" + debianIp + "/");
        http.put("status", httpStatus);
        http.put("latenciaMs", httpLatenciaMs);
        http.put("medidoEm", httpMedidoEm > 0 ? httpMedidoEm : null);
        r.put("http", http);
        return r;
    }
}
