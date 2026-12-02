package com.flux.recorrencias.interno;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecorrenciaRepository extends JpaRepository<Recorrencia, Long> {

    @Query(value = "select pg_advisory_xact_lock(hashtextextended('recorrencias:' || cast(:usuarioId as text), 0))",
            nativeQuery = true)
    void travarRecorrenciasDoUsuario(@Param("usuarioId") Long usuarioId);

    Optional<Recorrencia> findByIdAndUsuarioId(Long id, Long usuarioId);

    List<Recorrencia> findAllByUsuarioId(Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    long countByUsuarioIdAndCategoriaIdIn(Long usuarioId, Collection<Long> categoriaIds);

    /**
     * Fatia 07c: a descrição, a frequência e o "valor varia" das recorrências, por projeção. A entidade não entra no contexto
     * da transação, e a leitura das ocorrências depois da trava de recorrências vê o que mudou no meio do caminho.
     */
    List<ResumoDaRecorrencia> findAllByUsuarioIdAndIdIn(Long usuarioId, Collection<Long> ids);

    /** A projeção de {@link #findAllByUsuarioIdAndIdIn}. */
    interface ResumoDaRecorrencia {

        Long getId();

        String getDescricao();

        Frequencia getFrequencia();

        boolean isValorVaria();
    }
}
