package com.flux.importacao.interno;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.flux.importacao.interno.leitura.ExtratoLido;
import com.flux.recorrencias.RecorrenciasNaImportacao;

/**
 * A provável duplicada da confirmação à mão (decisão 37 da Fatia 07c), na conta e na fatura. Depois da regra de sempre, uma
 * linha nova e um lançamento (ou compra à vista) à mão ligado a uma ocorrência efetivada, ainda não pareado, formam um par
 * quando são do mesmo sinal e parecidos ({@link RecorrenciasNaImportacao#parecida}, com o valor do lançamento como base e os
 * 50% da recorrência que varia). Como na ligação (decisão 34), os pares saem numa ordem só: menos dias, menos diferença de
 * valor, a linha mais antiga, o número da linha e o id do lançamento; cada linha e cada lançamento entram uma vez. Cada linha
 * só olha os lançamentos dos 7 dias em volta dela, como na ligação.
 */
final class ProvavelDaConfirmacao {

    /** Um lançamento à mão ligado: o id (o mesmo que a regra de sempre usa para parear), a data, o valor com sinal e a ligação. */
    record Alvo(long id, LocalDate data, BigDecimal valor, RecorrenciasNaImportacao.ConfirmadaAMao confirmada) {
    }

    private record Par(ExtratoLido.Linha linha, Alvo alvo, long dias, BigDecimal diferenca) {
    }

    private static final Comparator<Par> ORDEM = Comparator.comparingLong(Par::dias)
            .thenComparing(Par::diferenca)
            .thenComparing(par -> par.linha().data())
            .thenComparingInt(par -> par.linha().numero())
            .thenComparingLong(par -> par.alvo().id());

    private ProvavelDaConfirmacao() {
    }

    /** Pelo número da linha, o alvo de cada linha nova que vira provável; {@code pareados} ganha os ids dos alvos escolhidos. */
    static Map<Integer, Alvo> escolher(List<ExtratoLido.Linha> novas, List<Alvo> alvos, Set<Long> pareados) {
        Map<LocalDate, List<Alvo>> porData = alvos.stream().collect(Collectors.groupingBy(Alvo::data));
        List<Par> pares = new ArrayList<>();
        for (ExtratoLido.Linha linha : novas) {
            for (long dia = -RecorrenciasNaImportacao.DIAS; dia <= RecorrenciasNaImportacao.DIAS; dia++) {
                for (Alvo alvo : porData.getOrDefault(linha.data().plusDays(dia), List.of())) {
                    if (!pareados.contains(alvo.id()) && alvo.valor().signum() == linha.valor().signum()
                            && RecorrenciasNaImportacao.parecida(linha.data(), linha.valor(), alvo.data(), alvo.valor().abs(),
                                    alvo.confirmada().valorVaria())) {
                        pares.add(new Par(linha, alvo, Math.abs(dia), linha.valor().abs().subtract(alvo.valor().abs()).abs()));
                    }
                }
            }
        }
        pares.sort(ORDEM);
        Map<Integer, Alvo> escolhidos = new HashMap<>();
        for (Par par : pares) {
            if (!escolhidos.containsKey(par.linha().numero()) && pareados.add(par.alvo().id())) {
                escolhidos.put(par.linha().numero(), par.alvo());
            }
        }
        return escolhidos;
    }
}
