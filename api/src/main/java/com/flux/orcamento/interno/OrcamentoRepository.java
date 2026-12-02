package com.flux.orcamento.interno;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

    List<Orcamento> findAllByUsuarioIdAndMes(Long usuarioId, LocalDate mes);

    boolean existsByUsuarioIdAndMes(Long usuarioId, LocalDate mes);

    long countByUsuarioIdAndCategoriaIdIn(Long usuarioId, Collection<Long> categoriaIds);

    /** O primeiro mês com algum limite; vazio sem nenhum. */
    @Query("select min(o.mes) from Orcamento o where o.usuarioId = :usuarioId")
    Optional<LocalDate> primeiroMes(@Param("usuarioId") Long usuarioId);

    /** O último mês com algum limite antes de {@code mes}; vazio sem nenhum. */
    @Query("select max(o.mes) from Orcamento o where o.usuarioId = :usuarioId and o.mes < :mes")
    Optional<LocalDate> ultimoMesAntes(@Param("usuarioId") Long usuarioId, @Param("mes") LocalDate mes);
}
