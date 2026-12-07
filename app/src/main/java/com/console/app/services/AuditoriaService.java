package com.console.app.services;

import com.console.app.models.RegistroAuditoria;
import com.console.app.repositories.AuditoriaRepository;
import com.console.app.security.FiltroSessao;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Trilha de auditoria (§7.3). Cada evento tem usuário, perfil, recurso, ação, instante, resultado,
 * identificador de correlação da requisição e detalhes sanitizados. Não há operação de edição ou exclusão.
 */
@Service
public class AuditoriaService {

    private static final Pattern SEGREDO = Pattern.compile("(?i)(password|senha|token|secret|pass)\s*[=:]\s*[^&\s,;]+");

    @Autowired
    private AuditoriaRepository auditoriaRepository;

    public void registrar(String recurso, String acao, String resultado, String detalhes) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String usuario = (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) ? auth.getName() : "SISTEMA";
        String perfil = "SISTEMA";
        if (auth != null && auth.getAuthorities() != null && !"SISTEMA".equals(usuario)) {
            perfil = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .map(r -> r.replace("ROLE_", ""))
                    .findFirst()
                    .orElse("DESCONHECIDO");
        }
        registrarComo(usuario, perfil, recurso, acao, resultado, detalhes);
    }

    /** Para eventos sem usuário autenticado (ex.: login recusado). */
    public void registrarComo(String usuario, String perfil, String recurso, String acao, String resultado, String detalhes) {
        RegistroAuditoria log = new RegistroAuditoria(correlacaoAtual(), limitar(usuario, 64), perfil,
                limitar(recurso, 200), acao, resultado, sanitizar(detalhes));
        auditoriaRepository.save(log);
    }

    /** Para eventos de tarefas em segundo plano: mantém o identificador de correlação da solicitação. */
    public void registrarComCorrelacao(String correlationId, String usuario, String perfil, String recurso, String acao,
                                       String resultado, String detalhes) {
        auditoriaRepository.save(new RegistroAuditoria(correlationId, limitar(usuario, 64), perfil,
                limitar(recurso, 200), acao, resultado, sanitizar(detalhes)));
    }

    public static String correlacaoAtual() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs == null) return null;
        Object id = attrs.getAttribute(FiltroSessao.ATRIBUTO_CORRELACAO, RequestAttributes.SCOPE_REQUEST);
        return id instanceof String s ? s : null;
    }

    /** Administrador: global. Operador: só as próprias ações. Leitor: bloqueado na rota. */
    public List<RegistroAuditoria> consultarLogsPorPermissao() {
        return buscar(null, null, null, 0, 500).getContent();
    }

    public Page<RegistroAuditoria> buscar(String usuario, String resultado, String texto, int pagina, int tamanho) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return Page.empty();
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRADOR"));
        String filtroUsuario = isAdmin ? vazioParaNulo(usuario) : auth.getName();
        return auditoriaRepository.buscar(filtroUsuario, vazioParaNulo(resultado), vazioParaNulo(texto),
                PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamanho, 10), 500)));
    }

    public static String sanitizar(String texto) {
        if (texto == null) return "";
        String limpo = SEGREDO.matcher(texto).replaceAll("$1=***");
        return limitar(limpo, 950);
    }

    private static String limitar(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String vazioParaNulo(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
