package com.console.app.models;

import jakarta.persistence.*;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = true)
    private String username;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String perfil;

    private boolean ativo = true;

    /** Caixas de e-mail de teste que o usuário pode consultar (ex.: "aluno,suporte"). Perfil não dá acesso automático. */
    private String caixasEmail;

    private java.time.LocalDateTime criadoEm;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getPerfil() { return perfil; }
    public void setPerfil(String perfil) { this.perfil = perfil; }
    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    public String getCaixasEmail() { return caixasEmail; }
    public void setCaixasEmail(String caixasEmail) { this.caixasEmail = caixasEmail; }
    public java.time.LocalDateTime getCriadoEm() { return criadoEm; }
    public void setCriadoEm(java.time.LocalDateTime criadoEm) { this.criadoEm = criadoEm; }

    public java.util.List<String> listaCaixas() {
        if (caixasEmail == null || caixasEmail.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(caixasEmail.split(",")).map(String::trim).filter(c -> !c.isEmpty()).toList();
    }
}
