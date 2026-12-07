package com.console.app.controllers;

import com.console.app.models.Usuario;
import com.console.app.repositories.UsuarioRepository;
import com.console.app.security.RoleCheck;
import com.console.app.services.AuditoriaService;
import com.console.app.services.EmailService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Acesso às caixas de teste por atribuição explícita ao usuário (§5.2):
 * ser administrador do painel não dá acesso a todas as caixas.
 */
@Controller
public class EmailController {

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,190}$");

    private final EmailService emailService;
    private final UsuarioRepository usuarios;
    private final AuditoriaService auditoria;

    public EmailController(EmailService emailService, UsuarioRepository usuarios, AuditoriaService auditoria) {
        this.emailService = emailService;
        this.usuarios = usuarios;
        this.auditoria = auditoria;
    }

    private List<String> caixasDo(Authentication auth) {
        return usuarios.findByUsername(auth.getName()).map(Usuario::listaCaixas).orElse(List.of());
    }

    @GetMapping("/email")
    public String paginaEmail(@RequestParam(value = "conta", required = false) String conta,
                              @RequestParam(value = "pasta", defaultValue = "INBOX") String pasta,
                              Authentication auth, Model model) {
        List<String> minhas = caixasDo(auth);
        model.addAttribute("caixas", minhas);
        model.addAttribute("podeEnviar", RoleCheck.canOperate(auth));
        if (minhas.isEmpty()) {
            model.addAttribute("semCaixa", true);
            return "email";
        }
        String caixa = conta == null ? minhas.get(0) : conta;
        if (!minhas.contains(caixa)) {
            auditoria.registrar("EMAIL:" + caixa, "CONSULTAR_CAIXA", "RECUSADO", "Caixa não atribuída ao usuário");
            model.addAttribute("mensagemErro", "A caixa " + caixa + " não está atribuída ao seu usuário.");
            caixa = minhas.get(0);
        }
        String folder = "Sent".equals(pasta) ? "Sent" : "INBOX";
        model.addAttribute("contaSelecionada", caixa);
        model.addAttribute("pastaSelecionada", folder);
        try {
            model.addAttribute("mensagens", emailService.listar(caixa, folder));
            auditoria.registrar("EMAIL:" + caixa + "/" + folder, "CONSULTAR_CAIXA", "SUCESSO", "listagem de cabeçalhos");
        } catch (Exception e) {
            model.addAttribute("mensagens", List.of());
            model.addAttribute("erroImap", "Dovecot indisponível ou credencial recusada: " + e.getMessage());
            auditoria.registrar("EMAIL:" + caixa + "/" + folder, "CONSULTAR_CAIXA", "FALHA", e.getMessage());
        }
        return "email";
    }

    @PostMapping({"/email/enviar", "/enviar-email"})
    public String enviarEmail(@RequestParam("remetente") String remetente,
                              @RequestParam("destinatario") String destinatario,
                              @RequestParam("assunto") String assunto,
                              @RequestParam("mensagem") String mensagem,
                              Authentication auth, RedirectAttributes ra) {
        if (!RoleCheck.canOperate(auth)) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Perfil sem permissão de envio");
            ra.addFlashAttribute("mensagemErro", "Seu perfil não pode enviar mensagens de teste.");
            return "redirect:/email";
        }
        if (!caixasDo(auth).contains(remetente)) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Remetente não atribuído ao usuário");
            ra.addFlashAttribute("mensagemErro", "Você só pode enviar a partir das caixas atribuídas ao seu usuário.");
            return "redirect:/email";
        }
        if (!EMAIL.matcher(destinatario).matches() || assunto.isBlank() || assunto.length() > 150 || mensagem.length() > 5000) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Campos inválidos");
            ra.addFlashAttribute("mensagemErro", "Destinatário, assunto (até 150) ou mensagem (até 5000 caracteres) inválidos.");
            return "redirect:/email?conta=" + remetente;
        }
        EmailService.ResultadoEnvio r = emailService.enviar(remetente, destinatario, assunto, mensagem);
        String resultado = !r.smtpAceito() ? "FALHA" : (r.copiaEnviados() && r.entregue()) ? "SUCESSO" : "PARCIAL";
        // O corpo da mensagem não é registrado (§7.3).
        auditoria.registrar("EMAIL:" + remetente, "ENVIAR", resultado,
                "id=" + r.id() + " para=" + destinatario + " smtp=" + r.smtpAceito() + " enviados=" + r.copiaEnviados() + " entrega=" + r.entregue());
        ra.addFlashAttribute("envio", r);
        return "redirect:/email?conta=" + remetente;
    }
}
