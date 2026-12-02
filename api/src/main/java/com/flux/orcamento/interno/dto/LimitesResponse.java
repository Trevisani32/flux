package com.flux.orcamento.interno.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resposta de GET /api/orcamento/limites (Fatia 07d, decisão 45): as categorias de despesa ativas, cada principal seguida
 * das subcategorias ativas dela, em ordem alfabética; {@code limite} é o do mês (nulo sem limite) e
 * {@code gastoDoMesAnterior}, o gasto de {@code mesAnterior} (na principal, com as subcategorias).
 */
public record LimitesResponse(String mes, String mesAnterior, List<Categoria> categorias) {

    public record Categoria(Long id, String nome, Long principalId, BigDecimal limite, BigDecimal gastoDoMesAnterior) {
    }
}
