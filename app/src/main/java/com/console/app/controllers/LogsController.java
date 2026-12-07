package com.console.app.controllers;

import com.console.app.services.AuditoriaService;
import com.console.app.services.SshService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Logs técnicos (§4): serviço da lista permitida, janela de linhas, filtro por texto e por gravidade,
 * paginação no backend. O conteúdo é tratado como texto (th:text escapa HTML).
 */
@Controller
public class LogsController {

    private static final int POR_PAGINA = 50;
    private static final Pattern ERRO = Pattern.compile("(?i)\\b(error|err|fail(ed|ure)?|fatal|crit(ical)?|denied|refused|reject(ed)?|panic)\\b|\" [45]\\d\\d ");
    private static final Pattern AVISO = Pattern.compile("(?i)\\b(warn(ing)?|notice|timeout|retry)\\b");

    private final SshService sshService;
    private final AuditoriaService auditoriaService;

    public LogsController(SshService sshService, AuditoriaService auditoriaService) {
        this.sshService = sshService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping("/logs")
    public String logs(@RequestParam(value = "service", defaultValue = "geral") String servico,
                       @RequestParam(value = "lines", defaultValue = "500") int janela,
                       @RequestParam(value = "q", required = false) String texto,
                       @RequestParam(value = "nivel", defaultValue = "todos") String nivel,
                       @RequestParam(value = "pagina", defaultValue = "1") int pagina,
                       Model model) {
        String id = SshService.LOGS_PERMITIDOS.contains(servico) ? servico : "geral";
        int linhasJanela = List.of(100, 500, 1000, 2000).contains(janela) ? janela : 500;
        String filtro = texto == null ? "" : texto.trim();
        if (filtro.length() > 80) filtro = filtro.substring(0, 80);
        String niv = List.of("todos", "erro", "aviso").contains(nivel) ? nivel : "todos";

        SshService.Resultado r = sshService.obterLogs(id, linhasJanela);
        List<String> linhas = Arrays.stream(r.saida().split("\\R")).filter(l -> !l.isBlank()).toList();
        String f = filtro.toLowerCase(Locale.ROOT);
        List<String> filtradas = new java.util.ArrayList<>(linhas.stream()
                .filter(l -> f.isEmpty() || l.toLowerCase(Locale.ROOT).contains(f))
                .filter(l -> switch (niv) {
                    case "erro" -> ERRO.matcher(l).find();
                    case "aviso" -> ERRO.matcher(l).find() || AVISO.matcher(l).find();
                    default -> true;
                })
                .toList());
        java.util.Collections.reverse(filtradas); // mais recentes primeiro

        int total = filtradas.size();
        int paginas = Math.max(1, (total + POR_PAGINA - 1) / POR_PAGINA);
        int p = Math.min(Math.max(pagina, 1), paginas);
        List<String> pag = filtradas.subList(Math.min((p - 1) * POR_PAGINA, total), Math.min(p * POR_PAGINA, total));

        auditoriaService.registrar("LOGS:" + id, "CONSULTAR", r.codigo() >= 0 ? "SUCESSO" : "FALHA",
                "janela=" + linhasJanela + " filtro=" + (filtro.isEmpty() ? "-" : filtro) + " nivel=" + niv);

        model.addAttribute("servicos", SshService.LOGS_PERMITIDOS);
        model.addAttribute("selectedService", id);
        model.addAttribute("selectedLines", linhasJanela);
        model.addAttribute("q", filtro);
        model.addAttribute("nivel", niv);
        model.addAttribute("linhas", pag);
        model.addAttribute("pagina", p);
        model.addAttribute("paginas", paginas);
        model.addAttribute("total", total);
        model.addAttribute("lidas", linhas.size());
        model.addAttribute("erroLeitura", r.codigo() != 0 && !r.erro().isBlank() ? r.erro() : null);
        return "logs";
    }
}
