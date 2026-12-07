package com.console.app.repositories;

import com.console.app.models.TarefaOperacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TarefaRepository extends JpaRepository<TarefaOperacao, Long> {
    List<TarefaOperacao> findTop20ByOrderByCriadaEmDesc();
    List<TarefaOperacao> findTop20BySolicitadoPorOrderByCriadaEmDesc(String usuario);
    Optional<TarefaOperacao> findByChaveIdempotencia(String chave);
    List<TarefaOperacao> findByAlvoAndStatusIn(String alvo, Collection<String> status);
    List<TarefaOperacao> findByStatusIn(Collection<String> status);
    List<TarefaOperacao> findTop5ByAlvoOrderByCriadaEmDesc(String alvo);
}
