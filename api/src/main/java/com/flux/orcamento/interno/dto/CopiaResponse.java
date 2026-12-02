package com.flux.orcamento.interno.dto;

/** Resposta de POST /api/orcamento/copia (Fatia 07d, decisão 41): de que mês, quantos limites e quantos ficaram fora. */
public record CopiaResponse(String de, int limites, int arquivadas) {
}
