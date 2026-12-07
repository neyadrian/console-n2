package com.console.app.controllers;

import com.console.app.models.RegistroAuditoria;
import com.console.app.services.AuditoriaService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

@Controller
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    @GetMapping("/auditoria")
    public String auditoria(@RequestParam(required = false) String usuario,
                            @RequestParam(required = false) String resultado,
                            @RequestParam(required = false) String q,
                            @RequestParam(defaultValue = "0") int pagina,
                            Model model) {
        Page<RegistroAuditoria> page = auditoriaService.buscar(usuario, resultado, q, pagina, 50);
        model.addAttribute("registros", page.getContent());
        model.addAttribute("page", page);
        model.addAttribute("fUsuario", usuario);
        model.addAttribute("fResultado", resultado);
        model.addAttribute("fQ", q);
        return "auditoria";
    }

    /** Exportação CSV (também auditada, §7.3). Respeita o mesmo escopo da tela. */
    @GetMapping("/auditoria/exportar.csv")
    public ResponseEntity<byte[]> exportar(@RequestParam(required = false) String usuario,
                                           @RequestParam(required = false) String resultado,
                                           @RequestParam(required = false) String q) {
        Page<RegistroAuditoria> page = auditoriaService.buscar(usuario, resultado, q, 0, 500);
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        StringBuilder sb = new StringBuilder("instante;usuario;perfil;recurso;acao;resultado;correlacao;detalhes\n");
        for (RegistroAuditoria r : page.getContent()) {
            sb.append(String.join(";", r.getInstante().format(fmt), csv(r.getUsuario()), csv(r.getPerfil()), csv(r.getRecurso()),
                    csv(r.getAcao()), csv(r.getResultado()), csv(r.getCorrelationId()), csv(r.getDetalhesSanitizados()))).append('\n');
        }
        auditoriaService.registrar("AUDITORIA", "EXPORTAR_CSV", "SUCESSO", page.getNumberOfElements() + " registros");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=auditoria-console-n2.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Aspas e neutralização de fórmulas (=, +, -, @) para abrir com segurança em planilhas. */
    private static String csv(String v) {
        if (v == null) return "\"\"";
        String s = v.replace("\"", "\"\"").replace("\n", " ");
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s + "\"";
    }
}
