package com.console.app.controllers;

import com.console.app.services.DebianAgentService;
import com.console.app.services.DebianMetricsService;
import com.console.app.services.NotificacaoService;
import com.console.app.services.SshService;
import com.console.app.services.VdiService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Menu "Servidores" (§4) e área de notificações (§2). O painel gerencia um servidor (Debian-Servidor);
 * o host Windows aparece como servidor de virtualização, operado apenas pelo agente VDI.
 */
@Controller
public class ServidoresController {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final Pattern VOLTAR = Pattern.compile("^/[a-z0-9/-]{0,60}$");

    private final DebianMetricsService metricas;
    private final SshService ssh;
    private final DebianAgentService agente;
    private final VdiService vdi;
    private final NotificacaoService notificacoes;

    public ServidoresController(DebianMetricsService metricas, SshService ssh, DebianAgentService agente,
                                VdiService vdi, NotificacaoService notificacoes) {
        this.metricas = metricas;
        this.ssh = ssh;
        this.agente = agente;
        this.vdi = vdi;
        this.notificacoes = notificacoes;
    }

    @GetMapping("/servidores")
    public String servidores(Model model) {
        Map<String, Object> m = metricas.getMetricsData();
        model.addAttribute("m", m);
        long ativos = m.get("services") instanceof Map<?, ?> s ? s.values().stream().filter("active"::equals).count() : 0;
        model.addAttribute("servicosAtivos", ativos);
        model.addAttribute("servicosTotal", DebianMetricsService.SERVICOS.size());
        model.addAttribute("teste", ssh.testarConexao());
        model.addAttribute("agenteSsh", agente.estado("ssh"));
        model.addAttribute("vdiInfra", vdi.obterStatusInfraestrutura());
        if (m.get("uptimeSeg") instanceof Number up) {
            long seg = up.longValue();
            model.addAttribute("uptime", (seg / 86400) + " d " + (seg % 86400 / 3600) + " h " + (seg % 3600 / 60) + " min");
        }
        if (m.get("ultimaColetaValida") instanceof Number t) {
            model.addAttribute("ultimaColeta", Instant.ofEpochMilli(t.longValue()).atZone(ZoneId.systemDefault()).format(HORA));
        }
        return "servidores";
    }

    @GetMapping("/notificacoes")
    public String notificacoes(Model model, Authentication auth, HttpServletRequest request) {
        model.addAttribute("lista", notificacoes.resumo(auth, request.getSession(false), 24 * 7, 100));
        return "notificacoes";
    }

    @PostMapping("/notificacoes/vistas")
    public String marcarVistas(HttpServletRequest request, @RequestParam(value = "voltar", defaultValue = "/notificacoes") String voltar) {
        notificacoes.marcarVistas(request.getSession());
        // Só caminhos internos (evita redirecionamento aberto).
        return "redirect:" + (VOLTAR.matcher(voltar).matches() ? voltar : "/notificacoes");
    }
}
