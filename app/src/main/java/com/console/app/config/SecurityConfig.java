package com.console.app.config;

import com.console.app.models.Usuario;
import com.console.app.repositories.UsuarioRepository;
import com.console.app.security.FiltroSessao;
import com.console.app.security.LimitadorLogin;
import com.console.app.services.AuditoriaService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Autorização por rota (§7). A mesma regra é repetida nos serviços sensíveis (VDI, e-mail, usuários),
 * então esconder um botão nunca é o único controle.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public UserDetailsService userDetailsService(UsuarioRepository usuarioRepository) {
        return username -> {
            Usuario u = usuarioRepository.findByUsername(username)
                    .orElseThrow(() -> new UsernameNotFoundException("credenciais inválidas"));
            return User.builder()
                    .username(u.getUsername())
                    .password(u.getPasswordHash())
                    .roles(u.getPerfil())
                    .disabled(!u.isAtivo())
                    .build();
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, AuditoriaService auditoriaService,
                                                   LimitadorLogin limitador,
                                                   @Value("${app.session.absolute-timeout:8h}") Duration maximoSessao) throws Exception {
        http
                .addFilterBefore(new FiltroSessao(limitador, auditoriaService, maximoSessao), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/css/**", "/js/**", "/img/**", "/fonts/**", "/error").permitAll()

                        // Somente ADMINISTRADOR: usuários/permissões e alteração de configurações (§7)
                        .requestMatchers("/usuarios/**", "/config/**", "/servicos/configurar/**",
                                "/ssh/hostname/**", "/ssh/restore/**", "/pki/operar/inicializar/**").hasRole("ADMINISTRADOR")

                        // Auditoria: admin = global, operador = próprias ações (filtrado no serviço), leitor = não
                        .requestMatchers("/auditoria/**").hasAnyRole("ADMINISTRADOR", "OPERADOR")

                        // Escrita e operações: leitor não
                        .requestMatchers(
                                "/arquivos/upload/**", "/ftp/upload/**",
                                "/email/enviar/**", "/enviar-email/**",
                                "/servicos/operar/**",
                                "/dns/operar/**",
                                "/dhcp/operar/**",
                                "/vdi/solicitar/**", "/vdi/operar/**",
                                "/pki/operar/**", "/pki/emitir/**", "/pki/revogar/**", "/pki/renovar/**"
                        ).hasAnyRole("ADMINISTRADOR", "OPERADOR")

                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler((request, response, authentication) -> {
                            limitador.registrarSucesso(authentication.getName(), request.getRemoteAddr());
                            // Nova sessão a cada login (fixação de sessão é tratada pelo Spring) e nenhuma ação pendente é repetida.
                            auditoriaService.registrar("SESSAO", "LOGIN", "SUCESSO", "Login a partir de " + request.getRemoteAddr());
                            response.sendRedirect(request.getContextPath() + "/dashboard");
                        })
                        .failureHandler((request, response, exception) -> {
                            String userTentado = request.getParameter("username");
                            limitador.registrarFalha(userTentado, request.getRemoteAddr());
                            auditoriaService.registrarComo(userTentado == null ? "?" : userTentado, "ANONIMO", "SESSAO", "LOGIN", "RECUSADO",
                                    "Falha de autenticação a partir de " + request.getRemoteAddr());
                            response.sendRedirect(request.getContextPath() + "/login?error");
                        })
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            if (authentication != null) {
                                auditoriaService.registrarComo(authentication.getName(),
                                        authentication.getAuthorities().stream().findFirst().map(a -> a.getAuthority().replace("ROLE_", "")).orElse("?"),
                                        "SESSAO", "LOGOUT", "SUCESSO", "Sessão encerrada pelo usuário");
                            }
                            response.sendRedirect(request.getContextPath() + "/login?logout");
                        })
                        .permitAll()
                )
                .sessionManagement(s -> s
                        .invalidSessionUrl("/login?expirada")
                        .sessionFixation(f -> f.changeSessionId()))
                .headers(h -> h
                        .contentSecurityPolicy(c -> c.policyDirectives(
                                "default-src 'self'; script-src 'self' https://cdn.jsdelivr.net; "
                                        + "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; font-src 'self' https://cdn.jsdelivr.net; "
                                        + "img-src 'self' data:; frame-ancestors 'none'; form-action 'self'"))
                        .referrerPolicy(r -> r.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN)))
                .exceptionHandling(ex -> ex
                        // API: 401 em vez de redirecionar (o painel volta ao login sozinho)
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), new AntPathRequestMatcher("/api/**"))
                        .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/login"), new AntPathRequestMatcher("/**"))
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            auditoriaService.registrar("ROTA:" + request.getMethod() + " " + request.getRequestURI(), "ACESSO_NEGADO", "RECUSADO",
                                    "Perfil sem permissão ou token CSRF inválido");
                            if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
                                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                            } else {
                                response.sendRedirect(request.getContextPath() + "/dashboard?erro=AcessoNegado");
                            }
                        })
                );

        return http.build();
    }

    /**
     * Usuários iniciais apenas em banco vazio. A senha inicial vem de app.bootstrap.password
     * (variável APP_BOOTSTRAP_PASSWORD); sem ela, nenhum usuário é criado e o log avisa.
     * As caixas de e-mail são atribuídas por usuário, não por perfil.
     */
    @Bean
    public CommandLineRunner initUsers(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                                       @Value("${app.bootstrap.password:}") String senhaInicial) {
        return args -> {
            if (usuarioRepository.count() == 0) {
                if (senhaInicial.isBlank()) {
                    org.slf4j.LoggerFactory.getLogger(SecurityConfig.class)
                            .warn("Banco sem usuários e APP_BOOTSTRAP_PASSWORD vazio: nenhum usuário inicial criado.");
                    return;
                }
                criar(usuarioRepository, passwordEncoder, "admin", senhaInicial, "ADMINISTRADOR", "aluno");
                criar(usuarioRepository, passwordEncoder, "operador", senhaInicial, "OPERADOR", "suporte");
                criar(usuarioRepository, passwordEncoder, "leitor", senhaInicial, "LEITOR", "");
            } else {
                // Migração de dados da versão anterior: atribui as caixas de teste que cada conta já usava.
                usuarioRepository.findAll().forEach(u -> {
                    if (u.getCaixasEmail() == null) {
                        u.setCaixasEmail(switch (u.getUsername()) {
                            case "admin" -> "aluno";
                            case "operador" -> "suporte";
                            default -> "";
                        });
                        usuarioRepository.save(u);
                    }
                });
            }
        };
    }

    private static void criar(UsuarioRepository repo, PasswordEncoder enc, String nome, String senha, String perfil, String caixas) {
        Usuario u = new Usuario();
        u.setUsername(nome);
        u.setPasswordHash(enc.encode(senha));
        u.setPerfil(perfil);
        u.setCaixasEmail(caixas);
        u.setCriadoEm(LocalDateTime.now());
        repo.save(u);
    }
}
