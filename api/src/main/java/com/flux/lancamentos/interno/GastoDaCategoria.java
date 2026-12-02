package com.flux.lancamentos.interno;

import java.math.BigDecimal;

/**
 * Fatia 07d: a soma com sinal das despesas de uma categoria num mês (projeção da consulta). Um record de primeiro nível: o
 * {@code new} do JPQL não resolve record aninhado.
 */
public record GastoDaCategoria(Long categoriaId, BigDecimal soma) {
}
