package com.console.app.repositories;

import com.console.app.models.InstanciaVdi;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InstanciaVdiRepository extends JpaRepository<InstanciaVdi, Long> {
    List<InstanciaVdi> findAllByOrderByCriadaEmDesc();
    List<InstanciaVdi> findByProprietarioOrderByCriadaEmDesc(String proprietario);
    long countByProprietarioAndEstadoNotIn(String proprietario, List<String> estadosFinais);
    long countByEstadoIn(List<String> estadosAtivos);
    List<InstanciaVdi> findByEstadoIn(List<String> estados);
    Optional<InstanciaVdi> findByChaveSolicitacao(String chave);
}
