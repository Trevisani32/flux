package com.flux.importacao.interno.dto;

import java.math.BigDecimal;
import java.util.List;

import com.flux.lancamentos.LancamentosImportados;

/**
 * Resposta de POST /api/importacoes (decisão 27). {@code entraramPorOutra}: linhas marcadas que
 * outra importação gravou entre a revisão e a confirmação; {@code jaImportadas}: as outras linhas já
 * importadas, sem essas (o resultado diz "3 linhas já tinham entrado por outra importação" e "34 já
 * tinham sido importadas" sem repetir as 3). {@code mesDaUltimaLinha} ("2026-11") é o mês do "Ver
 * lançamentos". Sem nenhuma linha gravada, {@code importacaoId} é nulo e nada fica no histórico.
 * {@code pares} (Fatia 04c, decisão 35): as linhas gravadas com um só par possível de transferência,
 * para o resultado sugerir "Converter"; nada é convertido sozinho.
 */
public record ResultadoResponse(
        Long importacaoId,
        Long contaId,
        String contaNome,
        int importadas,
        int desmarcadas,
        int jaImportadas,
        int deFora,
        int entraramPorOutra,
        BigDecimal saldoDeHoje,
        String mesDaUltimaLinha,
        List<LancamentosImportados.ParSugerido> pares,
        Long cartaoId,
        String cartaoNome,
        String fatura,
        int lancamentos,
        List<Parcelada> parceladas,
        int corrigidas,
        List<PrevistoConfirmado> previstosConfirmados,
        int ligacoesPerdidas) {

    public ResultadoResponse(Long importacaoId, Long contaId, String contaNome, int importadas, int desmarcadas, int jaImportadas,
                             int deFora, int entraramPorOutra, BigDecimal saldoDeHoje, String mesDaUltimaLinha,
                             List<LancamentosImportados.ParSugerido> pares, List<PrevistoConfirmado> previstosConfirmados,
                             int ligacoesPerdidas) {
        this(importacaoId, contaId, contaNome, importadas, desmarcadas, jaImportadas, deFora, entraramPorOutra, saldoDeHoje,
                mesDaUltimaLinha, pares, null, null, null, 0, List.of(), 0, previstosConfirmados, ligacoesPerdidas);
    }

    /** Fatia 07c: uma ocorrência confirmada pela importação, com a descrição da recorrência e a data prevista. */
    public record PrevistoConfirmado(Long recorrenciaId, java.time.LocalDate periodo, String descricao, java.time.LocalDate data) {
    }

    public record Parcelada(String descricao, int parcelaInicial, int parcelas) {
    }
}
