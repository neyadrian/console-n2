package com.console.app.services;

import com.console.app.models.TarefaOperacao;
import com.console.app.repositories.TarefaRepository;
import com.console.app.security.RoleCheck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Fluxo de uma operação de serviço (§6):
 * 1. autoriza e valida; 2. registra a tarefa (SOLICITADA) com identificador antes de executar,
 * recusa repetição (mesma chave) e operação concorrente no mesmo serviço;
 * 3. executa pelo agente e consulta o estado novamente antes de concluir;
 * 4. em timeout, marca RESULTADO_DESCONHECIDO e reconcilia com o estado real.
 */
@Service
public class TarefaService {

    private static final Logger log = LoggerFactory.getLogger(TarefaService.class);
    private static final Pattern CHAVE = Pattern.compile("^[A-Za-z0-9-]{8,64}$");
    private static final List<String> EM_ANDAMENTO = List.of(TarefaOperacao.SOLICITADA, TarefaOperacao.EM_EXECUCAO);

    private final TarefaRepository repo;
    private final DebianAgentService agente;
    private final AuditoriaService auditoria;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "tarefa-servico");
        t.setDaemon(true);
        return t;
    });

    public TarefaService(TarefaRepository repo, DebianAgentService agente, AuditoriaService auditoria) {
        this.repo = repo;
        this.agente = agente;
        this.auditoria = auditoria;
    }

    public synchronized TarefaOperacao solicitar(String servico, String acao, String chave, Authentication auth) {
        if (!DebianAgentService.SERVICOS_VALIDOS.contains(servico) || !DebianAgentService.ACOES_VALIDAS.contains(acao)) {
            auditoria.registrar("SERVICO:" + servico, String.valueOf(acao).toUpperCase(), "RECUSADO", "Serviço ou ação fora da lista permitida");
            throw new IllegalArgumentException("Serviço ou ação não permitida.");
        }
        if ("ssh".equals(servico) && "stop".equals(acao) && !RoleCheck.isAdmin(auth)) {
            auditoria.registrar("SERVICO:ssh", "STOP", "RECUSADO", "Parar o canal SSH exige ADMINISTRADOR");
            throw new IllegalArgumentException("Parar o SSH exige perfil administrador.");
        }
        if (chave == null || !CHAVE.matcher(chave).matches()) {
            throw new IllegalArgumentException("Formulário sem chave de solicitação; recarregue a página.");
        }
        var existente = repo.findByChaveIdempotencia(chave);
        if (existente.isPresent()) {
            auditoria.registrar("SERVICO:" + servico, acao.toUpperCase(), "REPETIDA",
                    "Solicitação repetida ignorada; tarefa original #" + existente.get().getId());
            return existente.get();
        }
        List<TarefaOperacao> ativas = repo.findByAlvoAndStatusIn(servico, EM_ANDAMENTO);
        if (!ativas.isEmpty()) {
            auditoria.registrar("SERVICO:" + servico, acao.toUpperCase(), "RECUSADO",
                    "Operação concorrente: tarefa #" + ativas.get(0).getId() + " ainda em andamento");
            throw new IllegalStateException("Já existe a tarefa #" + ativas.get(0).getId() + " em andamento para " + servico + ".");
        }

        TarefaOperacao t = new TarefaOperacao();
        t.setTipo("SERVICO");
        t.setAlvo(servico);
        t.setAcao(acao);
        t.setStatus(TarefaOperacao.SOLICITADA);
        t.setSolicitadoPor(auth.getName());
        t.setPerfilSolicitante(RoleCheck.perfil(auth));
        t.setChaveIdempotencia(chave);
        t.setCorrelationId(AuditoriaService.correlacaoAtual());
        repo.save(t);
        auditoria.registrar("SERVICO:" + servico, acao.toUpperCase(), "SOLICITADA", "tarefa #" + t.getId());
        Long id = t.getId();
        executor.submit(() -> executar(id));
        return t;
    }

    void executar(Long id) {
        TarefaOperacao t = repo.findById(id).orElseThrow();
        long inicio = System.currentTimeMillis();
        t.setStatus(TarefaOperacao.EM_EXECUCAO);
        t.setIniciadaEm(LocalDateTime.now());
        t.setEstadoAntes(agente.estado(t.getAlvo()));
        repo.save(t);

        String esperado = "stop".equals(t.getAcao()) ? "inactive" : "active";
        String status;
        String msg;
        try {
            DebianAgentService.Resposta r = agente.chamar(t.getAlvo(), t.getAcao());
            if (r.http() == 403) {
                status = TarefaOperacao.FALHA;
                msg = "o agente recusou o token";
            } else {
                String depois = aguardarEstado(t.getAlvo(), esperado, Duration.ofSeconds(10));
                t.setEstadoDepois(depois);
                if (esperado.equals(depois)) {
                    status = TarefaOperacao.CONCLUIDA;
                    msg = "estado verificado: " + depois;
                } else {
                    status = TarefaOperacao.FALHA;
                    msg = "esperado " + esperado + ", obtido " + depois + (r.detalhe().isBlank() ? "" : " | " + r.detalhe());
                }
            }
        } catch (DebianAgentService.ResultadoDesconhecidoException e) {
            // A operação pode ter ocorrido: reconcilia consultando o estado.
            String depois = agente.estado(t.getAlvo());
            t.setEstadoDepois(depois);
            if (esperado.equals(depois)) {
                status = TarefaOperacao.CONCLUIDA;
                msg = "confirmada por reconciliação após " + e.getMessage();
            } else {
                status = TarefaOperacao.DESCONHECIDO;
                msg = e.getMessage() + "; estado atual: " + depois + ". Confira antes de repetir.";
            }
        } catch (Exception e) {
            status = TarefaOperacao.FALHA;
            msg = e.getMessage();
        }
        t.setStatus(status);
        t.setMensagemRetorno(msg);
        t.setFinalizadaEm(LocalDateTime.now());
        t.setDuracaoMs(System.currentTimeMillis() - inicio);
        repo.save(t);
        auditoria.registrarComCorrelacao(t.getCorrelationId(), t.getSolicitadoPor(), t.getPerfilSolicitante(),
                "SERVICO:" + t.getAlvo(), t.getAcao().toUpperCase(), status,
                "tarefa #" + t.getId() + " " + t.getEstadoAntes() + " -> " + t.getEstadoDepois() + " em " + t.getDuracaoMs() + " ms; " + msg);
    }

    private String aguardarEstado(String servico, String esperado, Duration limite) {
        long fim = System.currentTimeMillis() + limite.toMillis();
        String estado = agente.estado(servico);
        while (!esperado.equals(estado) && System.currentTimeMillis() < fim) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            estado = agente.estado(servico);
        }
        return estado;
    }

    /** Após reinício do backend, tarefas que estavam em andamento são reconciliadas com o estado real. */
    @EventListener(ApplicationReadyEvent.class)
    public void reconciliarAoIniciar() {
        for (TarefaOperacao t : repo.findByStatusIn(EM_ANDAMENTO)) {
            String estado = agente.estado(t.getAlvo());
            String esperado = "stop".equals(t.getAcao()) ? "inactive" : "active";
            t.setEstadoDepois(estado);
            t.setStatus(TarefaOperacao.DESCONHECIDO);
            t.setMensagemRetorno("backend reiniciado durante a execução; estado atual " + estado
                    + (esperado.equals(estado) ? " (compatível com a ação)" : " (diferente do esperado)") + ". Confira antes de repetir.");
            t.setFinalizadaEm(LocalDateTime.now());
            repo.save(t);
            auditoria.registrarComCorrelacao(t.getCorrelationId(), "SISTEMA", "SISTEMA", "SERVICO:" + t.getAlvo(),
                    "RECONCILIAR", TarefaOperacao.DESCONHECIDO, "tarefa #" + t.getId() + ": " + t.getMensagemRetorno());
            log.warn("Tarefa #{} reconciliada após reinício: {}", t.getId(), t.getMensagemRetorno());
        }
    }

    /** Estado das tarefas é informação operacional: visível a todos os perfis (somente leitura). */
    public List<TarefaOperacao> recentes() {
        return repo.findTop20ByOrderByCriadaEmDesc();
    }

    public TarefaOperacao obter(Long id) {
        return repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Tarefa não encontrada."));
    }

    public List<TarefaOperacao> ultimasDoServico(String servico) {
        return repo.findTop5ByAlvoOrderByCriadaEmDesc(servico);
    }
}
