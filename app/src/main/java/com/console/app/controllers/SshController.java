package com.console.app.controllers;

import com.console.app.security.RoleCheck;
import com.console.app.services.AuditoriaService;
import com.console.app.services.DebianAgentService;
import com.console.app.services.SshService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
public class SshController {

    private final SshService sshService;
    private final DebianAgentService agente;
    private final AuditoriaService auditoria;

    public SshController(SshService sshService, DebianAgentService agente, AuditoriaService auditoria) {
        this.sshService = sshService;
        this.agente = agente;
        this.auditoria = auditoria;
    }

    @GetMapping("/ssh")
    public String paginaSsh(Model model) {
        Map<String, String> teste = sshService.testarConexao();
        auditoria.registrar("SSH:" + sshService.getHost(), "TESTAR_CONEXAO", "true".equals(teste.get("ok")) ? "SUCESSO" : "FALHA",
                teste.getOrDefault("erro", teste.get("hostKey")));
        model.addAttribute("teste", teste);
        model.addAttribute("estadoAgente", agente.estado("ssh"));
        model.addAttribute("currentHost", sshService.getCurrentHostname());
        model.addAttribute("originalHost", sshService.getOriginalHostname());
        return "ssh";
    }

    @PostMapping("/ssh/hostname")
    public String alterarHostname(@RequestParam("newHostname") String newHostname, Authentication auth, RedirectAttributes ra) {
        if (!RoleCheck.isAdmin(auth)) {
            auditoria.registrar("SSH:hostname", "ALTERAR", "RECUSADO", "Perfil " + RoleCheck.perfil(auth));
            ra.addFlashAttribute("mensagemErro", "Somente o administrador altera o hostname.");
            return "redirect:/ssh";
        }
        String anterior = sshService.getCurrentHostname();
        String r = sshService.setHostname(newHostname);
        boolean ok = !r.startsWith("Erro");
        auditoria.registrar("SSH:hostname", "ALTERAR", ok ? "SUCESSO" : "FALHA", anterior + " -> " + newHostname + (ok ? "" : " | " + r));
        ra.addFlashAttribute(ok ? "mensagemSucesso" : "mensagemErro", r);
        return "redirect:/ssh";
    }

    @PostMapping("/ssh/restore")
    public String restaurarHostname(Authentication auth, RedirectAttributes ra) {
        if (!RoleCheck.isAdmin(auth)) {
            auditoria.registrar("SSH:hostname", "RESTAURAR", "RECUSADO", "Perfil " + RoleCheck.perfil(auth));
            ra.addFlashAttribute("mensagemErro", "Somente o administrador restaura o hostname.");
            return "redirect:/ssh";
        }
        String r = sshService.restoreOriginalHostname();
        boolean ok = !r.startsWith("Erro");
        auditoria.registrar("SSH:hostname", "RESTAURAR", ok ? "SUCESSO" : "FALHA", r);
        ra.addFlashAttribute(ok ? "mensagemSucesso" : "mensagemErro", r);
        return "redirect:/ssh";
    }
}
