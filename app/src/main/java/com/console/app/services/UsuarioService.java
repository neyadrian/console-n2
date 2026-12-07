package com.console.app.services;

import com.console.app.models.Usuario;
import com.console.app.repositories.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class UsuarioService {

    public static final List<String> PERFIS = List.of("ADMINISTRADOR", "OPERADOR", "LEITOR");
    /** Caixas de teste existentes no Dovecot. */
    public static final List<String> CAIXAS = List.of("aluno", "suporte");
    private static final Pattern NOME = Pattern.compile("^[a-z][a-z0-9._-]{2,31}$");

    private final UsuarioRepository repo;
    private final PasswordEncoder encoder;
    private final AuditoriaService auditoria;

    public UsuarioService(UsuarioRepository repo, PasswordEncoder encoder, AuditoriaService auditoria) {
        this.repo = repo;
        this.encoder = encoder;
        this.auditoria = auditoria;
    }

    public List<Usuario> listar() {
        return repo.findAll(org.springframework.data.domain.Sort.by("username"));
    }

    public String criar(String username, String senha, String perfil, List<String> caixas) {
        String nome = username == null ? "" : username.trim().toLowerCase();
        if (!NOME.matcher(nome).matches()) recusar("USUARIO:" + nome, "CRIAR", "Nome inválido: use 3 a 32 caracteres minúsculos, números, ponto, hífen ou sublinhado.");
        if (repo.findByUsername(nome).isPresent()) recusar("USUARIO:" + nome, "CRIAR", "Já existe um usuário com esse nome.");
        validarSenha(nome, senha);
        validarPerfil(nome, perfil);
        Usuario u = new Usuario();
        u.setUsername(nome);
        u.setPasswordHash(encoder.encode(senha));
        u.setPerfil(perfil);
        u.setCaixasEmail(caixasValidas(caixas));
        u.setCriadoEm(LocalDateTime.now());
        repo.save(u);
        auditoria.registrar("USUARIO:" + nome, "CRIAR", "SUCESSO", "perfil=" + perfil + " caixas=" + u.getCaixasEmail());
        return "Usuário " + nome + " criado com perfil " + perfil + ".";
    }

    public String atualizar(Long id, String perfil, List<String> caixas, boolean ativo, String quemAltera) {
        Usuario u = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));
        validarPerfil(u.getUsername(), perfil);
        if (u.getUsername().equals(quemAltera) && (!"ADMINISTRADOR".equals(perfil) || !ativo)) {
            recusar("USUARIO:" + u.getUsername(), "ALTERAR", "Você não pode remover o próprio perfil de administrador nem se desativar.");
        }
        String antes = "perfil=" + u.getPerfil() + " caixas=" + u.getCaixasEmail() + " ativo=" + u.isAtivo();
        u.setPerfil(perfil);
        u.setCaixasEmail(caixasValidas(caixas));
        u.setAtivo(ativo);
        repo.save(u);
        String depois = "perfil=" + perfil + " caixas=" + u.getCaixasEmail() + " ativo=" + ativo;
        auditoria.registrar("USUARIO:" + u.getUsername(), "ALTERAR_PERMISSOES", "SUCESSO", antes + " -> " + depois);
        return "Permissões de " + u.getUsername() + " atualizadas.";
    }

    public String redefinirSenha(Long id, String senha) {
        Usuario u = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));
        validarSenha(u.getUsername(), senha);
        u.setPasswordHash(encoder.encode(senha));
        repo.save(u);
        auditoria.registrar("USUARIO:" + u.getUsername(), "REDEFINIR_SENHA", "SUCESSO", "senha alterada (valor não registrado)");
        return "Senha de " + u.getUsername() + " redefinida.";
    }

    private void validarSenha(String nome, String senha) {
        if (senha == null || senha.length() < 8 || senha.length() > 72) {
            recusar("USUARIO:" + nome, "VALIDAR_SENHA", "A senha deve ter entre 8 e 72 caracteres.");
        }
    }

    private void validarPerfil(String nome, String perfil) {
        if (!PERFIS.contains(perfil)) recusar("USUARIO:" + nome, "VALIDAR_PERFIL", "Perfil inválido.");
    }

    private String caixasValidas(List<String> caixas) {
        if (caixas == null) return "";
        return String.join(",", caixas.stream().filter(CAIXAS::contains).distinct().toList());
    }

    private void recusar(String recurso, String acao, String motivo) {
        auditoria.registrar(recurso, acao, "RECUSADO", motivo);
        throw new IllegalArgumentException(motivo);
    }
}
