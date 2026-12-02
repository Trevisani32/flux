package com.flux.recorrencias.interno;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.flux.recorrencias.RecorrenciasNaImportacao;
import com.flux.recorrencias.RecorrenciasNaImportacao.Candidata;
import com.flux.recorrencias.RecorrenciasNaImportacao.Candidatas;
import com.flux.recorrencias.RecorrenciasNaImportacao.Movimento;
import com.flux.recorrencias.interno.dto.OcorrenciaResponse;

/**
 * As ligações da revisão da importação (decisões 33 e 34 da Fatia 07c). Não lê o banco: recebe as ocorrências visíveis.
 * Um par (linha, ocorrência) serve quando a ocorrência é da conta (ou do cartão) da importação, do tipo do sinal da linha e
 * parecida com ela ({@link RecorrenciasNaImportacao#parecida}). Os pares saem numa ordem só: menos dias de diferença, depois
 * menos diferença de valor, depois a linha mais antiga, o número da linha, a data da ocorrência, a recorrência e o período.
 * As candidatas de uma linha são os pares dela nessa ordem; a sugerida sai um a um, pela mesma ordem, entre as linhas que
 * vêm marcadas: o par entra quando nem a linha nem a ocorrência já entraram. Cada linha só olha as ocorrências dos 7 dias em
 * volta dela, para o custo crescer com as linhas e não com linhas vezes ocorrências.
 */
final class EscolhaDasLigacoes {

    private static final Comparator<Par> ORDEM = Comparator.comparingLong(Par::dias)
            .thenComparing(Par::diferenca)
            .thenComparing(par -> par.movimento().data())
            .thenComparingInt(par -> par.movimento().linha())
            .thenComparing(par -> par.ocorrencia().data())
            .thenComparing(par -> par.ocorrencia().recorrenciaId())
            .thenComparing(par -> par.ocorrencia().periodo());

    private EscolhaDasLigacoes() {
    }

    static List<Candidatas> escolher(Long contaId, Long cartaoId, List<Movimento> movimentos, List<OcorrenciaResponse> ocorrencias) {
        Map<LocalDate, List<OcorrenciaResponse>> porData = ocorrencias.stream().collect(Collectors.groupingBy(OcorrenciaResponse::data));
        List<Par> pares = new ArrayList<>();
        for (Movimento movimento : movimentos) {
            for (long dia = -RecorrenciasNaImportacao.DIAS; dia <= RecorrenciasNaImportacao.DIAS; dia++) {
                for (OcorrenciaResponse ocorrencia : porData.getOrDefault(movimento.data().plusDays(dia), List.of())) {
                    if (serve(contaId, cartaoId, movimento, ocorrencia)) {
                        pares.add(new Par(movimento, ocorrencia, Math.abs(dia),
                                movimento.valor().abs().subtract(ocorrencia.valorPrevisto()).abs()));
                    }
                }
            }
        }
        pares.sort(ORDEM);
        Map<Integer, List<Candidata>> candidatas = new HashMap<>();
        Map<Integer, Candidata> sugeridas = new HashMap<>();
        Set<String> tomadas = new HashSet<>();
        for (Par par : pares) {
            int linha = par.movimento().linha();
            candidatas.computeIfAbsent(linha, chave -> new ArrayList<>()).add(candidata(par.ocorrencia()));
            if (par.movimento().sugerir() && !sugeridas.containsKey(linha) && tomadas.add(chave(par.ocorrencia()))) {
                sugeridas.put(linha, candidata(par.ocorrencia()));
            }
        }
        return movimentos.stream().map(movimento -> new Candidatas(movimento.linha(),
                List.copyOf(candidatas.getOrDefault(movimento.linha(), List.of())), sugeridas.get(movimento.linha()))).toList();
    }

    /** O par serve: a conta (ou o cartão) da importação, o tipo do sinal da linha e a linha parecida com a ocorrência. */
    static boolean serve(Long contaId, Long cartaoId, Movimento movimento, OcorrenciaResponse ocorrencia) {
        boolean lugar = contaId != null ? contaId.equals(ocorrencia.contaId()) : cartaoId != null && cartaoId.equals(ocorrencia.cartaoId());
        String tipo = movimento.valor().signum() < 0 ? "DESPESA" : movimento.valor().signum() > 0 ? "RECEITA" : "";
        return lugar && tipo.equals(ocorrencia.tipo()) && RecorrenciasNaImportacao.parecida(movimento.data(), movimento.valor(),
                ocorrencia.data(), ocorrencia.valorPrevisto(), ocorrencia.valorVaria());
    }

    static String chave(OcorrenciaResponse ocorrencia) {
        return ocorrencia.recorrenciaId() + ":" + ocorrencia.periodo();
    }

    private static Candidata candidata(OcorrenciaResponse ocorrencia) {
        return new Candidata(ocorrencia.recorrenciaId(), ocorrencia.periodo(), ocorrencia.data(), ocorrencia.descricao(),
                ocorrencia.valor(), ocorrencia.valorVaria(), ocorrencia.atrasada(), ocorrencia.categoriaId());
    }

    private record Par(Movimento movimento, OcorrenciaResponse ocorrencia, long dias, BigDecimal diferenca) {
    }
}
