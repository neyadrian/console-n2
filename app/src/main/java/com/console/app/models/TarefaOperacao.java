package com.console.app.models;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Tarefa operacional (§6). Estados: SOLICITADA, EM_EXECUCAO, CONCLUIDA, FALHA, RESULTADO_DESCONHECIDO.
 * A chave de idempotência vem do formulário: reenviar o mesmo formulário devolve a mesma tarefa.
 */
@Entity
@Table(name = "tarefas")
public class TarefaOperacao {

    public static final String SOLICITADA = "SOLICITADA";
    public static final String EM_EXECUCAO = "EM_EXECUCAO";
    public static final String CONCLUIDA = "CONCLUIDA";
    public static final String FALHA = "FALHA";
    public static final String DESCONHECIDO = "RESULTADO_DESCONHECIDO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String tipo;
    private String alvo;
    private String acao;
    private String status;
    private String solicitadoPor;
    private String perfilSolicitante;

    @Column(unique = true)
    private String chaveIdempotencia;

    private LocalDateTime criadaEm = LocalDateTime.now();
    private LocalDateTime iniciadaEm;
    private LocalDateTime finalizadaEm;
    private Long duracaoMs;
    private String estadoAntes;
    private String estadoDepois;
    private String correlationId;

    @Column(length = 1000)
    private String mensagemRetorno;

    public boolean emAndamento() {
        return SOLICITADA.equals(status) || EM_EXECUCAO.equals(status);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getAlvo() { return alvo; }
    public void setAlvo(String alvo) { this.alvo = alvo; }
    public String getAcao() { return acao; }
    public void setAcao(String acao) { this.acao = acao; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSolicitadoPor() { return solicitadoPor; }
    public void setSolicitadoPor(String solicitadoPor) { this.solicitadoPor = solicitadoPor; }
    public String getPerfilSolicitante() { return perfilSolicitante; }
    public void setPerfilSolicitante(String perfilSolicitante) { this.perfilSolicitante = perfilSolicitante; }
    public String getChaveIdempotencia() { return chaveIdempotencia; }
    public void setChaveIdempotencia(String chaveIdempotencia) { this.chaveIdempotencia = chaveIdempotencia; }
    public LocalDateTime getCriadaEm() { return criadaEm; }
    public void setCriadaEm(LocalDateTime criadaEm) { this.criadaEm = criadaEm; }
    public LocalDateTime getIniciadaEm() { return iniciadaEm; }
    public void setIniciadaEm(LocalDateTime iniciadaEm) { this.iniciadaEm = iniciadaEm; }
    public LocalDateTime getFinalizadaEm() { return finalizadaEm; }
    public void setFinalizadaEm(LocalDateTime finalizadaEm) { this.finalizadaEm = finalizadaEm; }
    public Long getDuracaoMs() { return duracaoMs; }
    public void setDuracaoMs(Long duracaoMs) { this.duracaoMs = duracaoMs; }
    public String getEstadoAntes() { return estadoAntes; }
    public void setEstadoAntes(String estadoAntes) { this.estadoAntes = estadoAntes; }
    public String getEstadoDepois() { return estadoDepois; }
    public void setEstadoDepois(String estadoDepois) { this.estadoDepois = estadoDepois; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getMensagemRetorno() { return mensagemRetorno; }
    public void setMensagemRetorno(String mensagemRetorno) { this.mensagemRetorno = mensagemRetorno; }
}
