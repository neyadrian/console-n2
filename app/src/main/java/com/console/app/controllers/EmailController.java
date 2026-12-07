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
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Webmail das caixas de teste. O acesso é por atribuição explícita ao usuário (§5.2):
 * ser administrador do painel não dá acesso a todas as caixas. Ler e responder ficam
 * restritos às caixas atribuídas; o corpo das mensagens nunca vai para a auditoria.
 */
@Controller
public class EmailController {

    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,190}$");
    private static final Pattern MESSAGE_ID = Pattern.compile("^<[^<>\\s]{1,250}>$");
    private static final Pattern REFERENCIAS = Pattern.compile("^(<[^<>\\s]{1,250}>)( <[^<>\\s]{1,250}>){0,20}$");
    private static final int LIMITE_CITACAO = 3000;

    public record Caixa(String nome, String endereco, int naoLidas) { }

    public record Rascunho(String para, String assunto, String corpo, String emRespostaA, String referencias, boolean resposta) { }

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

    private static String endereco(String caixa) {
        return caixa + "@" + EmailService.DOMINIO;
    }

    private static String url(String conta, String pasta) {
        return UriComponentsBuilder.fromPath("/email").queryParam("conta", conta).queryParam("pasta", pasta).build().toUriString();
    }

    @GetMapping("/email")
    public String paginaEmail(@RequestParam(value = "conta", required = false) String conta,
                              @RequestParam(value = "pasta", defaultValue = "INBOX") String pasta,
                              @RequestParam(value = "uid", required = false) Long uid,
                              @RequestParam(value = "responder", defaultValue = "false") boolean responder,
                              @RequestParam(value = "novo", defaultValue = "false") boolean novo,
                              Authentication auth, Model model) {
        List<String> minhas = caixasDo(auth);
        boolean podeEnviar = RoleCheck.canOperate(auth);
        model.addAttribute("podeEnviar", podeEnviar);
        if (minhas.isEmpty()) {
            model.addAttribute("semCaixa", true);
            return "email";
        }
        String caixa = conta == null ? minhas.get(0) : conta;
        if (!minhas.contains(caixa)) {
            auditoria.registrar("EMAIL:" + caixa, "CONSULTAR_CAIXA", "RECUSADO", "Caixa não atribuída ao usuário");
            model.addAttribute("mensagemErro", "A caixa " + caixa + " não está atribuída ao seu usuário.");
            caixa = minhas.get(0);
            uid = null;
        }
        String folder = "Sent".equals(pasta) ? "Sent" : "INBOX";
        model.addAttribute("contaSelecionada", caixa);
        model.addAttribute("enderecoSelecionado", endereco(caixa));
        model.addAttribute("pastaSelecionada", folder);

        // Abrir antes de listar: a mensagem aberta já aparece como lida na lista e na contagem.
        Optional<EmailService.MensagemCompleta> aberta = Optional.empty();
        if (uid != null && uid > 0) {
            try {
                aberta = emailService.ler(caixa, folder, uid);
                auditoria.registrar("EMAIL:" + caixa + "/" + folder, "LER_MENSAGEM", aberta.isPresent() ? "SUCESSO" : "FALHA",
                        "uid=" + uid + (aberta.isPresent() ? "" : " não encontrada"));
                if (aberta.isEmpty()) model.addAttribute("mensagemErro", "Mensagem não encontrada nesta pasta.");
            } catch (Exception e) {
                model.addAttribute("erroImap", "Não foi possível abrir a mensagem: " + e.getMessage());
            }
        }
        aberta.ifPresent(m -> model.addAttribute("aberta", m));

        model.addAttribute("caixas", minhas.stream().map(c -> new Caixa(c, endereco(c), emailService.naoLidas(c))).toList());
        try {
            model.addAttribute("mensagens", emailService.listar(caixa, folder));
            auditoria.registrar("EMAIL:" + caixa + "/" + folder, "CONSULTAR_CAIXA", "SUCESSO", "listagem de cabeçalhos");
        } catch (Exception e) {
            model.addAttribute("mensagens", List.of());
            model.addAttribute("erroImap", "Dovecot indisponível ou credencial recusada: " + e.getMessage());
            auditoria.registrar("EMAIL:" + caixa + "/" + folder, "CONSULTAR_CAIXA", "FALHA", e.getMessage());
        }

        if (podeEnviar) {
            if (responder && aberta.isPresent()) {
                model.addAttribute("rascunho", resposta(aberta.get()));
                model.addAttribute("compor", true);
            } else {
                // Destinatário sugerido: a outra caixa do laboratório.
                String outro = endereco("aluno".equals(caixa) ? "suporte" : "aluno");
                model.addAttribute("rascunho", new Rascunho(outro, "", "", null, null, false));
                model.addAttribute("compor", novo || aberta.isEmpty());
            }
        }
        return "email";
    }

    private static Rascunho resposta(EmailService.MensagemCompleta m) {
        String assunto = m.assunto().regionMatches(true, 0, "Re:", 0, 3) ? m.assunto() : "Re: " + m.assunto();
        String original = m.corpo().length() > LIMITE_CITACAO ? m.corpo().substring(0, LIMITE_CITACAO) + "\n[…]" : m.corpo();
        // O navegador descarta a primeira quebra de linha do <textarea>; uma a mais preserva a linha em branco.
        StringBuilder citacao = new StringBuilder("\n\n\nEm ").append(m.data()).append(", ").append(m.deEndereco()).append(" escreveu:\n");
        original.lines().forEach(l -> citacao.append("> ").append(l).append('\n'));
        String mid = m.messageId() != null && MESSAGE_ID.matcher(m.messageId()).matches() ? m.messageId() : null;
        String refs = m.referencias() != null && REFERENCIAS.matcher(m.referencias()).matches() ? m.referencias() : null;
        return new Rascunho(m.deEndereco(), assunto.length() > 150 ? assunto.substring(0, 150) : assunto,
                citacao.toString(), mid, mid == null ? null : refs, true);
    }

    @PostMapping({"/email/enviar", "/enviar-email"})
    public String enviarEmail(@RequestParam("remetente") String remetente,
                              @RequestParam("destinatario") String destinatario,
                              @RequestParam("assunto") String assunto,
                              @RequestParam("mensagem") String mensagem,
                              @RequestParam(value = "emRespostaA", required = false) String emRespostaA,
                              @RequestParam(value = "referencias", required = false) String referencias,
                              Authentication auth, RedirectAttributes ra) {
        if (!RoleCheck.canOperate(auth)) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Perfil sem permissão de envio");
            ra.addFlashAttribute("mensagemErro", "Seu perfil não pode enviar mensagens.");
            return "redirect:/email";
        }
        if (!caixasDo(auth).contains(remetente)) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Remetente não atribuído ao usuário");
            ra.addFlashAttribute("mensagemErro", "Você só pode enviar a partir das caixas atribuídas ao seu usuário.");
            return "redirect:/email";
        }
        boolean refInvalida = (emRespostaA != null && !emRespostaA.isBlank() && !MESSAGE_ID.matcher(emRespostaA).matches())
                || (referencias != null && !referencias.isBlank() && !REFERENCIAS.matcher(referencias).matches());
        if (!EMAIL.matcher(destinatario).matches() || assunto.isBlank() || assunto.length() > 150
                || mensagem.isBlank() || mensagem.length() > 5000 || refInvalida) {
            auditoria.registrar("EMAIL:" + remetente, "ENVIAR", "RECUSADO", "Campos inválidos");
            ra.addFlashAttribute("mensagemErro", "Destinatário, assunto (até 150) ou mensagem (até 5000 caracteres) inválidos.");
            return "redirect:" + url(remetente, "INBOX");
        }
        boolean ehResposta = emRespostaA != null && !emRespostaA.isBlank();
        EmailService.ResultadoEnvio r = emailService.enviar(remetente, destinatario, assunto, mensagem,
                ehResposta ? emRespostaA : null, ehResposta && referencias != null && !referencias.isBlank() ? referencias : null);
        String resultado = !r.smtpAceito() ? "FALHA" : (r.copiaEnviados() && r.entregue()) ? "SUCESSO" : "PARCIAL";
        // O corpo da mensagem não é registrado (§7.3).
        auditoria.registrar("EMAIL:" + remetente, ehResposta ? "RESPONDER" : "ENVIAR", resultado,
                "id=" + r.id() + " para=" + destinatario + " smtp=" + r.smtpAceito() + " enviados=" + r.copiaEnviados() + " entrega=" + r.entregue());
        ra.addFlashAttribute("envio", r);
        return "redirect:" + url(remetente, r.copiaEnviados() ? "Sent" : "INBOX");
    }
}
