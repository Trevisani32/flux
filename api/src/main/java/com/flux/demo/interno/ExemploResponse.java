package com.flux.demo.interno;

import java.time.LocalDate;

/**
 * Um extrato de exemplo de GET /api/demo/exemplos (Fatia 08a, decisão 18): o bastante para "Usar este exemplo" sem outra
 * consulta. {@code destino}: CONTA ou CARTAO. {@code contaId} ou {@code cartaoId}: o destino ativo com o nome do roteiro, ou
 * nulo se o visitante o renomeou, arquivou ou excluiu (a tela pede o destino). {@code fatura}: o mês (AAAA-MM) que a revisão
 * do cartão pede; nulo na conta. {@code inicio} e {@code fim}: o período do arquivo; {@code linhas}: quantas ele tem.
 */
public record ExemploResponse(String nome, String formato, String destino, Long contaId, Long cartaoId, String destinoNome,
                              String fatura, LocalDate inicio, LocalDate fim, int linhas) {
}
