package com.console.app.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Set;

/**
 * Cliente do agente de controle do Debian (porta 8090), independente do SSH.
 * Contrato em docs/api.md. O token vem de DEBIAN_AGENT_TOKEN (sem valor padrão no código).
 */
@Service
public class DebianAgentService {

    public record Resposta(int http, boolean sucesso, String estadoAtual, String detalhe) { }

    /** Falha de comunicação: a operação pode ou não ter ocorrido. */
    public static class ResultadoDesconhecidoException extends RuntimeException {
        public ResultadoDesconhecidoException(String msg, Throwable causa) { super(msg, causa); }
    }

    public static final Set<String> SERVICOS_VALIDOS = Set.of(
            "ssh", "apache2", "vsftpd", "postfix", "dovecot", "bind9", "kea-dhcp4-server");
    public static final Set<String> ACOES_VALIDAS = Set.of("start", "stop", "restart");

    @Value("${debian.agent.url:http://192.168.100.10:8090}")
    private String agentUrl;

    @Value("${debian.agent.token:}")
    private String agentToken;

    @Autowired
    private AuditoriaService auditoriaService;

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    /** Executa start/stop/restart/is-active pelo agente. Lança ResultadoDesconhecidoException em timeout/erro de rede. */
    public Resposta chamar(String servico, String acao) {
        if (!SERVICOS_VALIDOS.contains(servico) || !(ACOES_VALIDAS.contains(acao) || "is-active".equals(acao))) {
            throw new IllegalArgumentException("Serviço ou ação fora da lista permitida.");
        }
        try {
            String corpo = json.writeValueAsString(java.util.Map.of("servico", servico, "acao", acao));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(agentUrl))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .header("X-Agent-Token", agentToken)
                    .POST(HttpRequest.BodyPublishers.ofString(corpo))
                    .build();
            HttpResponse<String> r = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            String estado = "unknown";
            String detalhe = "";
            boolean ok = false;
            try {
                JsonNode n = json.readTree(r.body());
                estado = n.path("estadoAtual").asText("unknown");
                detalhe = n.path("detalhe").asText(n.path("erro").asText(""));
                ok = n.path("sucesso").asBoolean(false);
            } catch (Exception ignored) {
                detalhe = "resposta não JSON (HTTP " + r.statusCode() + ")";
            }
            return new Resposta(r.statusCode(), ok, estado, detalhe);
        } catch (HttpTimeoutException e) {
            throw new ResultadoDesconhecidoException("tempo esgotado aguardando o agente", e);
        } catch (java.io.IOException e) {
            throw new ResultadoDesconhecidoException("sem comunicação com o agente: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResultadoDesconhecidoException("interrompido", e);
        }
    }

    /** Estado pelo agente (não depende do SSH). */
    public String estado(String servico) {
        try {
            return chamar(servico, "is-active").estadoAtual();
        } catch (RuntimeException e) {
            return "unknown";
        }
    }

    /** Uso interno (ex.: reinício após alterar configuração). */
    public String controlarServico(String servico, String acao) {
        try {
            Resposta r = chamar(servico, acao);
            if (r.http() == 403) throw new IllegalStateException("O agente recusou o token.");
            auditoriaService.registrar("SERVICO:" + servico, acao.toUpperCase(), r.sucesso() ? "SUCESSO" : "FALHA",
                    "estado após a operação: " + r.estadoAtual() + (r.detalhe().isBlank() ? "" : " | " + r.detalhe()));
            if (!r.sucesso()) throw new IllegalStateException("O agente informou falha em " + servico + ": " + r.detalhe());
            return "Estado de " + servico + ": " + r.estadoAtual();
        } catch (ResultadoDesconhecidoException e) {
            auditoriaService.registrar("SERVICO:" + servico, acao.toUpperCase(), "RESULTADO_DESCONHECIDO", e.getMessage());
            throw new IllegalStateException("Sem confirmação do agente. Confira o estado antes de repetir.", e);
        }
    }
}
