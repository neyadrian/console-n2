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
}
