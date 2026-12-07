package com.console.app.security;

import com.console.app.services.AuditoriaService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Executado antes da autenticação:
 * 1. Gera o identificador de correlação da requisição (ou aceita um X-Correlation-Id bem formado)
 *    e o devolve no cabeçalho; a auditoria grava esse valor.
 * 2. Aplica a expiração absoluta da sessão (a expiração por inatividade é server.servlet.session.timeout).
 *    A requisição que chega com sessão vencida não é executada: volta ao login.
 * 3. Recusa POST /login enquanto o usuário ou o endereço estiver bloqueado pelo {@link LimitadorLogin}.
 */
public class FiltroSessao extends OncePerRequestFilter {

    public static final String ATRIBUTO_CORRELACAO = "console.correlationId";
    private static final Pattern ID_VALIDO = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    private final LimitadorLogin limitador;
    private final AuditoriaService auditoria;
    private final Duration maximo;

    public FiltroSessao(LimitadorLogin limitador, AuditoriaService auditoria,
                        @Value("${app.session.absolute-timeout:8h}") Duration maximo) {
        this.limitador = limitador;
        this.auditoria = auditoria;
        this.maximo = maximo;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String recebido = req.getHeader("X-Correlation-Id");
        String id = (recebido != null && ID_VALIDO.matcher(recebido).matches()) ? recebido : UUID.randomUUID().toString();
        req.setAttribute(ATRIBUTO_CORRELACAO, id);
        res.setHeader("X-Correlation-Id", id);
        MDC.put("correlationId", id);
        try {
            HttpSession sessao = req.getSession(false);
            if (sessao != null && System.currentTimeMillis() - sessao.getCreationTime() > maximo.toMillis()) {
                auditoria.registrar("SESSAO", "EXPIRACAO_ABSOLUTA", "SUCESSO", "Sessão encerrada após " + maximo.toHours() + " h");
                sessao.invalidate();
                SecurityContextHolder.clearContext();
                if (req.getRequestURI().startsWith(req.getContextPath() + "/api/")) {
                    res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                } else {
                    res.sendRedirect(req.getContextPath() + "/login?expirada");
                }
                return;
            }

            if ("POST".equals(req.getMethod()) && req.getRequestURI().equals(req.getContextPath() + "/login")) {
                String usuario = req.getParameter("username");
                if (limitador.bloqueado(usuario, req.getRemoteAddr())) {
                    auditoria.registrarComo(usuario == null ? "?" : usuario, "ANONIMO", "SESSAO", "LOGIN", "RECUSADO",
                            "Tentativas esgotadas: login bloqueado temporariamente para usuário/origem " + req.getRemoteAddr());
                    res.sendRedirect(req.getContextPath() + "/login?bloqueado");
                    return;
                }
            }
            chain.doFilter(req, res);
        } finally {
            MDC.remove("correlationId");
        }
    }
}
