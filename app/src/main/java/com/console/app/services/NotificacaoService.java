package com.console.app.services;

import com.console.app.models.RegistroAuditoria;
import com.console.app.repositories.AuditoriaRepository;
import com.console.app.security.RoleCheck;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Área de notificações (§2): derivada da auditoria e do estado atual coletado do Debian.
 * Não cria uma segunda fonte de verdade: cada notificação aponta para o registro de auditoria
 * (correlação) ou para a medida atual do monitor. A marca de "vistas" fica na sessão do usuário.
 */
@Service
public class NotificacaoService {

    public record Notificacao(LocalDateTime instante, String quando, String nivel, String titulo, String detalhe,
                              String link, String correlacao) { }

    public record Resumo(List<Notificacao> alertasAtivos, List<Notificacao> recentes, int naoVistas) { }

    static final String SESSAO_VISTAS = "notificacoesVistasEm";
    private static final List<String> ALERTAS = List.of("FALHA", "RECUSADO", "RESULTADO_DESCONHECIDO", "PARCIAL");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);

    private final AuditoriaRepository auditoria;
    private final DebianMetricsService metricas;

    public NotificacaoService(AuditoriaRepository auditoria, DebianMetricsService metricas) {
        this.auditoria = auditoria;
        this.metricas = metricas;
    }

    public Resumo resumo(Authentication auth, HttpSession sessao, int horas, int limite) {
        // A contagem considera até 100 eventos; a lista mostrada fica limitada a "limite".
        List<Notificacao> recentes = recentes(auth, horas, Math.max(limite, 100));
        LocalDateTime vistas = sessao == null ? null : (LocalDateTime) sessao.getAttribute(SESSAO_VISTAS);
        LocalDateTime corte = vistas != null ? vistas : LocalDateTime.now().minusHours(24);
        int naoVistas = (int) recentes.stream().filter(n -> n.instante().isAfter(corte)).count();
        if (recentes.size() > limite) recentes = recentes.subList(0, limite);
        List<Notificacao> ativos = alertasAtivos();
        return new Resumo(ativos, recentes, naoVistas + ativos.size());
    }

    public void marcarVistas(HttpSession sessao) {
        sessao.setAttribute(SESSAO_VISTAS, LocalDateTime.now());
    }

    List<Notificacao> recentes(Authentication auth, int horas, int limite) {
        boolean admin = RoleCheck.isAdmin(auth);
        String usuario = admin ? null : auth.getName();
        String proprio = "VDI:LAB-" + auth.getName().toUpperCase(Locale.ROOT) + "-%";
        List<Notificacao> lista = new ArrayList<>();
        for (RegistroAuditoria r : auditoria.notificacoes(LocalDateTime.now().minusHours(horas), usuario, proprio,
                ALERTAS, PageRequest.of(0, limite))) {
            lista.add(new Notificacao(r.getInstante(), r.getInstante().format(HORA), nivel(r), titulo(r),
                    resumir(r.getDetalhesSanitizados()), link(r.getRecurso(), RoleCheck.canOperate(auth)), r.getCorrelationId()));
        }
        return lista;
    }

    /** Estado atual (não é histórico): coleta SSH falhando, serviço fora de "active", site sem resposta 200. */
    @SuppressWarnings("unchecked")
    List<Notificacao> alertasAtivos() {
        Map<String, Object> m = metricas.getMetricsData();
        List<Notificacao> ativos = new ArrayList<>();
        LocalDateTime agora = LocalDateTime.now();
        String quando = "agora";
        if (!Boolean.TRUE.equals(m.get("sshOk"))) {
            ativos.add(new Notificacao(agora, quando, "erro", "Coleta do Debian sem resposta",
                    resumir(String.valueOf(m.getOrDefault("erro", "SSH indisponível"))), "/dashboard", null));
            return ativos;
        }
        Object servicos = m.get("services");
        if (servicos instanceof Map<?, ?> mapa) {
            ((Map<String, String>) mapa).forEach((servico, estado) -> {
                if (!"active".equals(estado)) {
                    ativos.add(new Notificacao(agora, quando, "erro", "Serviço " + servico + " está " + estado,
                            "Estado lido do systemd na última coleta.", "/servicos", null));
                }
            });
        }
        if (m.get("http") instanceof Map<?, ?> http && http.get("status") instanceof Number st && st.intValue() != 200) {
            ativos.add(new Notificacao(agora, quando, "aviso", "Site respondeu HTTP " + st, "Teste de saúde em " + http.get("alvo"),
                    "/dashboard", null));
        }
        return ativos;
    }

    private static String nivel(RegistroAuditoria r) {
        return switch (r.getResultado()) {
            case "FALHA", "RESULTADO_DESCONHECIDO" -> "erro";
            case "RECUSADO", "PARCIAL" -> "aviso";
            default -> "info";
        };
    }

    private static String titulo(RegistroAuditoria r) {
        if ("RECONCILIAR".equals(r.getAcao())) return r.getRecurso() + " · estado confirmado no host";
        String acao = r.getAcao().replace('_', ' ').toLowerCase(Locale.ROOT);
        String resultado = switch (r.getResultado()) {
            case "SUCESSO" -> "RECONCILIAR".equals(r.getAcao()) ? "estado atualizado" : "concluída";
            case "RESULTADO_DESCONHECIDO" -> "sem confirmação";
            default -> r.getResultado().toLowerCase(Locale.ROOT);
        };
        return r.getRecurso() + " · " + acao + " " + resultado;
    }

    private static String link(String recurso, boolean podeVerAuditoria) {
        String tipo = recurso == null ? "" : recurso.split(":", 2)[0];
        return switch (tipo) {
            case "VDI" -> "/vdi";
            case "SERVICO" -> "/tarefas";
            case "DNS" -> "/dns";
            case "DHCP" -> "/dhcp";
            case "PKI" -> "/pki";
            case "CONFIG" -> "/servicos";
            case "EMAIL" -> "/email";
            case "FTP" -> "/arquivos";
            default -> podeVerAuditoria ? "/auditoria" : "/notificacoes";
        };
    }

    private static String resumir(String texto) {
        if (texto == null) return "";
        return texto.length() > 160 ? texto.substring(0, 157) + "…" : texto;
    }
}
