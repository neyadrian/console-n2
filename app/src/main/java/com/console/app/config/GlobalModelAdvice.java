package com.console.app.config;

import com.console.app.security.RoleCheck;
import com.console.app.services.NotificacaoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

@ControllerAdvice
public class GlobalModelAdvice {

    @Value("${debian.server.ip}")
    private String servidorIp;

    private final NotificacaoService notificacoes;

    public GlobalModelAdvice(NotificacaoService notificacoes) {
        this.notificacoes = notificacoes;
    }

    @ModelAttribute
    public void addLoggedUser(Model model, Authentication authentication, HttpServletRequest request) {
        model.addAttribute("servidorIp", servidorIp);
        if (authentication != null && !(authentication instanceof AnonymousAuthenticationToken)) {
            model.addAttribute("usuarioLogado", authentication.getName());
            model.addAttribute("perfilLogado", RoleCheck.perfil(authentication));
            // Sino da barra superior: só em páginas (GET), não em POST que redireciona nem na API JSON.
            if ("GET".equals(request.getMethod()) && !request.getRequestURI().startsWith("/api/")) {
                model.addAttribute("notif", notificacoes.resumo(authentication, request.getSession(false), 24, 8));
                model.addAttribute("caminhoAtual", request.getRequestURI());
            }
        }
    }
}
