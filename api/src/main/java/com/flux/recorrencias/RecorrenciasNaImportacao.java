package com.flux.recorrencias;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * O que a importação de extratos e de faturas pede às recorrências (Fatia 07c, ADR 0024): as ocorrências que cada linha da
 * revisão pode ligar, a confirmação delas pela importação e as ocorrências confirmadas à mão de alguns lançamentos ou compras.
 * As ocorrências continuam calculadas (ADR 0022): a importação não vê a tabela das tratadas.
 */
public interface RecorrenciasNaImportacao {

    /** Até quantos dias de diferença, para os dois lados, uma linha se parece com uma ocorrência (decisões 33 e 37). */
    int DIAS = 3;

    /**
     * Decisões 33 e 37: a linha de {@code data} e {@code valor} (com sinal) se parece com o que foi previsto ou confirmado em
     * {@code dataDoAlvo}, de valor {@code base} (positivo), quando a diferença é de até 3 dias e a do valor sem sinal é de até
     * 10% da base (50% quando {@code varia}), com as fronteiras valendo. Não olha o sinal: quem chama confere o tipo.
     */
    static boolean parecida(LocalDate data, BigDecimal valor, LocalDate dataDoAlvo, BigDecimal base, boolean varia) {
        long dias = Math.abs(data.toEpochDay() - dataDoAlvo.toEpochDay());
        BigDecimal limite = base.multiply(varia ? new BigDecimal("0.50") : new BigDecimal("0.10"));
        return dias <= DIAS && valor.abs().subtract(base).abs().compareTo(limite) <= 0;
    }

    /**
     * Decisões 33 e 34: para cada movimento, na mesma ordem, as ocorrências que ele pode ligar (previstas ou atrasadas, não
     * tratadas, de recorrência não pausada, da conta ou do cartão, do mesmo tipo e parecidas), da melhor para a pior, e a
     * sugerida, escolhida uma a uma entre os movimentos com {@code sugerir}. Só lê, com um número fixo de consultas.
     */
    List<Candidatas> candidatas(Long usuarioId, Long contaId, Long cartaoId, List<Movimento> movimentos);

    /**
     * Decisão 36: grava, na ordem do pedido, cada ligação que ainda serve como a ocorrência efetivada do lançamento ou da
     * compra importados, e devolve as gravadas. Pega a trava de recorrências e confere de novo, sob ela, o que
     * {@code candidatas} conferiu; a ligação que não serve mais (tratada no meio do caminho, pausada, encerrada, de outro
     * usuário, repetida no pedido ou que deixou de ser parecida) fica de fora, sem erro. Exige uma transação aberta, em que
     * quem chama já pegou as travas de contas (ou de cartões) e de categorias.
     */
    List<Confirmada> confirmar(Long usuarioId, Long contaId, Long cartaoId, List<Ligacao> ligacoes);

    /**
     * Decisão 37, na conta: dos lançamentos com esses ids, os lançados à mão e ligados a uma ocorrência efetivada, com a
     * recorrência dela ({@code alvoId} é o id do lançamento). Sem ordem definida. Só lê, sem guardar as recorrências na
     * transação de quem chama.
     */
    List<ConfirmadaAMao> confirmadasAMao(Long usuarioId, Collection<Long> lancamentoIds);

    /**
     * Decisão 37, no cartão: das compras com esses ids, as lançadas à mão e ligadas a uma ocorrência efetivada, com a
     * recorrência dela ({@code alvoId} é o id da compra). Sem ordem definida. Só lê, como {@link #confirmadasAMao}.
     */
    List<ConfirmadaAMao> confirmadasAMaoNoCartao(Long usuarioId, Collection<Long> compraIds);

    /** Uma linha do arquivo: o número, a data e o valor com sinal. {@code sugerir}: a linha vem marcada na revisão. */
    record Movimento(int linha, LocalDate data, BigDecimal valor, boolean sugerir) {
    }

    /**
     * Uma ocorrência que a linha pode ligar. {@code data} é a prevista (no cartão, a da compra); {@code valor} é o previsto,
     * com o sinal do tipo e escala 2 (ADR 0002).
     */
    record Candidata(Long recorrenciaId, LocalDate periodo, LocalDate data, String descricao, BigDecimal valor, boolean valorVaria,
                     boolean atrasada, Long categoriaId) {
    }

    /** As candidatas de uma linha, da melhor para a pior, e a sugerida: uma delas, ou nula. */
    record Candidatas(int linha, List<Candidata> candidatas, Candidata sugerida) {
    }

    /** O pedido de uma ligação: a linha (com a data e o valor do banco), a ocorrência e o lançamento ou a compra gravados. */
    record Ligacao(int linha, LocalDate data, BigDecimal valor, Long recorrenciaId, LocalDate periodo, Long lancamentoId,
                   Long compraId) {
    }

    /** Uma ligação gravada: a linha, a ocorrência, a data prevista dela e a descrição da recorrência. */
    record Confirmada(int linha, Long recorrenciaId, LocalDate periodo, LocalDate data, String descricao) {
    }

    /**
     * Um lançamento (ou uma compra) à mão ligado a uma ocorrência: o id dele, a recorrência, a frequência ("MENSAL", "SEMANAL"
     * ou "ANUAL"), o período e se o valor varia.
     */
    record ConfirmadaAMao(Long alvoId, Long recorrenciaId, String descricao, String frequencia, LocalDate periodo,
                          boolean valorVaria) {
    }
}
