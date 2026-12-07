package com.console.app.models;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "instancias_vdi")
public class InstanciaVdi {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String nome;

    private String uuidVirtualBox;
    private String imagemBase = "BASE-LINUX-v1";
    private String perfil;
    private int cpus;
    private int ramMb;
    private String proprietario;
    private String ipAtribuido;

    private String estado;
    private LocalDateTime criadaEm = LocalDateTime.now();

    /** Chave enviada pelo formulário: repetir o envio devolve a mesma instância em vez de criar outra. */
    @Column(unique = true, length = 64)
    private String chaveSolicitacao;

    @Column(length = 500)
    private String ultimoErro;

    private LocalDateTime atualizadaEm;

    private String correlationId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getUuidVirtualBox() { return uuidVirtualBox; }
    public void setUuidVirtualBox(String uuidVirtualBox) { this.uuidVirtualBox = uuidVirtualBox; }
    public String getImagemBase() { return imagemBase; }
    public void setImagemBase(String imagemBase) { this.imagemBase = imagemBase; }
    public String getPerfil() { return perfil; }
    public void setPerfil(String perfil) { this.perfil = perfil; }
    public int getCpus() { return cpus; }
    public void setCpus(int cpus) { this.cpus = cpus; }
    public int getRamMb() { return ramMb; }
    public void setRamMb(int ramMb) { this.ramMb = ramMb; }
    public String getProprietario() { return proprietario; }
    public void setProprietario(String proprietario) { this.proprietario = proprietario; }
    public String getIpAtribuido() { return ipAtribuido; }
    public void setIpAtribuido(String ipAtribuido) { this.ipAtribuido = ipAtribuido; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public LocalDateTime getCriadaEm() { return criadaEm; }
    public void setCriadaEm(LocalDateTime criadaEm) { this.criadaEm = criadaEm; }

    public String getChaveSolicitacao() { return chaveSolicitacao; }
    public void setChaveSolicitacao(String chaveSolicitacao) { this.chaveSolicitacao = chaveSolicitacao; }
    public String getUltimoErro() { return ultimoErro; }
    public void setUltimoErro(String ultimoErro) { this.ultimoErro = ultimoErro; }
    public LocalDateTime getAtualizadaEm() { return atualizadaEm; }
    public void setAtualizadaEm(LocalDateTime atualizadaEm) { this.atualizadaEm = atualizadaEm; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }

    @PreUpdate
    @PrePersist
    void tocar() { this.atualizadaEm = LocalDateTime.now(); }
}
