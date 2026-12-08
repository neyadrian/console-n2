package com.console.app.repositories;

import com.console.app.models.RegistroAuditoria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Somente leitura e inserção: o painel não expõe edição nem exclusão de registros. */
public interface AuditoriaRepository extends JpaRepository<RegistroAuditoria, Long> {
    List<RegistroAuditoria> findAllByOrderByInstanteDesc();
    List<RegistroAuditoria> findByUsuarioOrderByInstanteDesc(String usuario);

    @Query("""
            select r from RegistroAuditoria r
            where (:usuario is null or r.usuario = :usuario)
              and (:resultado is null or r.resultado = :resultado)
              and (:texto is null or lower(r.recurso) like lower(concat('%', :texto, '%'))
                                  or lower(r.acao) like lower(concat('%', :texto, '%'))
                                  or r.correlationId = :texto)
            order by r.instante desc
            """)
    Page<RegistroAuditoria> buscar(@Param("usuario") String usuario, @Param("resultado") String resultado,
                                   @Param("texto") String texto, Pageable pageable);

    long countByInstanteBefore(LocalDateTime limite);

    /**
     * Fonte das notificações: alertas (falha, recusa, resultado desconhecido, parcial), transições
     * confirmadas pelo sistema (RECONCILIAR) e conclusões de tarefas de serviço. Com {@code usuario}
     * informado (perfis não administradores), só as próprias ações e as do sistema sobre as próprias
     * instâncias VDI ({@code recursoProprio}).
     */
    @Query("""
            select r from RegistroAuditoria r
            where r.instante >= :desde
              and (:usuario is null or r.usuario = :usuario
                   or (r.usuario = 'SISTEMA' and r.recurso like :recursoProprio))
              and (r.resultado in :alertas
                   or r.acao = 'RECONCILIAR'
                   or (r.recurso like 'SERVICO:%' and r.resultado = 'SUCESSO' and r.acao in ('START', 'STOP', 'RESTART')))
            order by r.instante desc
            """)
    List<RegistroAuditoria> notificacoes(@Param("desde") LocalDateTime desde, @Param("usuario") String usuario,
                                         @Param("recursoProprio") String recursoProprio,
                                         @Param("alertas") List<String> alertas, Pageable pageable);
}
