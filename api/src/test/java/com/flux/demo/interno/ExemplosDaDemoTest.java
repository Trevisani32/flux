package com.flux.demo.interno;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.flux.recorrencias.RecorrenciasNaImportacao;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Os extratos de exemplo em todo dia de 2027 (e 29/02/2028): as linhas no período, as prováveis duplicadas só onde o roteiro
 * tem o lançamento à mão, e as ligações (decisões 33 e 37 da 07c) só na água e no Spotify. As ITs conferem na API.
 */
class ExemplosDaDemoTest {

    private static List<LocalDate> datas() {
        List<LocalDate> datas = new ArrayList<>();
        for (LocalDate dia = LocalDate.of(2027, 1, 1); dia.getYear() == 2027; dia = dia.plusDays(1)) {
            datas.add(dia);
        }
        datas.add(LocalDate.of(2028, 2, 29));
        datas.add(LocalDate.of(2026, 12, 3));
        return datas;
    }

    private record Alvo(LocalDate data, BigDecimal valor, boolean varia) {
    }

    @Test
    void oExtratoDaContaTem9LinhasE2Duplicadas1Ligada() {
        for (LocalDate hoje : datas()) {
            RoteiroDaDemo roteiro = RoteiroDaDemo.para(hoje);
            ExemplosDaDemo.Arquivo ofx = ExemplosDaDemo.extrato(roteiro);
            assertThat(ofx.linhas()).as(hoje.toString()).hasSize(9)
                    .allSatisfy(l -> assertThat(l.data()).isBetween(hoje.withDayOfMonth(1), hoje));
            List<RoteiroDaDemo.Lancamento> daConta = roteiro.lancamentos.stream().filter(l -> "aurora".equals(l.conta())).toList();
            List<ExemplosDaDemo.Linha> novas = ofx.linhas().stream()
                    .filter(linha -> daConta.stream().noneMatch(l -> l.data().equals(linha.data()) && l.valor().equals(linha.valor())))
                    .toList();
            assertThat(novas).as(hoje.toString()).hasSize(7).noneMatch(l -> l.descricao().equals("PIX RECEBIDO FREELANCE"));
            assertThat(novas).as(hoje.toString()).filteredOn(l -> l.descricao().startsWith("AGUA")).hasSize(1);
            List<Alvo> aMao = alvosAMao(roteiro, daConta.stream().filter(l -> l.importacao() == null).toList());
            List<Alvo> previstas = previstas(roteiro, "aurora");
            for (ExemplosDaDemo.Linha linha : novas) {
                assertThat(aMao).as(hoje + " " + linha).noneMatch(alvo -> parecida(linha, alvo));
                List<Alvo> ligaveis = previstas.stream().filter(alvo -> parecida(linha, alvo)).toList();
                assertThat(ligaveis).as(hoje + " " + linha).hasSize(linha.descricao().startsWith("AGUA") ? 1 : 0);
            }
        }
    }

    @Test
    void aFaturaDoCartaoTem14LinhasE2Duplicadas1LigadaNoPeriodo() {
        for (LocalDate hoje : datas()) {
            RoteiroDaDemo roteiro = RoteiroDaDemo.para(hoje);
            ExemplosDaDemo.Arquivo csv = ExemplosDaDemo.fatura(roteiro);
            assertThat(csv.linhas()).as(hoje.toString()).hasSize(14);
            assertThat(csv.inicio()).as(hoje.toString()).isBeforeOrEqualTo(hoje.minusDays(23));
            assertThat(csv.linhas()).filteredOn(l -> !l.descricao().contains("PARCELA"))
                    .allSatisfy(l -> assertThat(l.data()).as(hoje + " " + l).isBetween(csv.inicio(), hoje));
            Map<String, RoteiroDaDemo.Compra> compras = roteiro.compras.stream()
                    .collect(Collectors.toMap(RoteiroDaDemo.Compra::ref, Function.identity()));
            List<RoteiroDaDemo.Lancamento> aVista = roteiro.lancamentos.stream()
                    .filter(l -> "sol".equals(l.cartao()) && compras.get(l.compra()).parcelas() == 1).toList();
            List<ExemplosDaDemo.Linha> iguais = csv.linhas().stream().filter(linha -> aVista.stream()
                    .anyMatch(l -> compras.get(l.compra()).data().equals(linha.data()) && l.valor().equals(linha.valor()))).toList();
            assertThat(iguais).as(hoje.toString()).extracting(ExemplosDaDemo.Linha::descricao).containsExactly("ATACADO FICTICIO");
            List<Alvo> aMao = new ArrayList<>();
            for (RoteiroDaDemo.Ocorrencia ocorrencia : roteiro.ocorrencias) {
                aVista.stream().filter(l -> ocorrencia.compra() != null && ocorrencia.compra().equals(l.compra())).forEach(l ->
                        aMao.add(new Alvo(compras.get(l.compra()).data(), l.valor(), false)));
            }
            assertThat(aMao).as(hoje.toString()).hasSize(12);
            Alvo spotifyDeHoje = new Alvo(hoje, RoteiroDaDemo.reais("-21.90"), false);
            assertThat(csv.linhas()).as(hoje.toString()).filteredOn(l -> l.descricao().startsWith("SPOTIFY")).singleElement()
                    .matches(l -> parecida(l, spotifyDeHoje));
            for (ExemplosDaDemo.Linha linha : csv.linhas()) {
                if (linha.valor().signum() < 0 && !linha.descricao().contains("PARCELA") && !iguais.contains(linha)) {
                    assertThat(aMao).as(hoje + " " + linha).noneMatch(alvo -> parecida(linha, alvo));
                    assertThat(parecida(linha, spotifyDeHoje)).as(hoje + " " + linha).isEqualTo(linha.descricao().startsWith("SPOTIFY"));
                }
            }
        }
    }

    /** Os lançamentos à mão ligados a uma ocorrência efetivada (decisão 37): a base é o valor do lançamento. */
    private static List<Alvo> alvosAMao(RoteiroDaDemo roteiro, List<RoteiroDaDemo.Lancamento> manuais) {
        Map<String, RoteiroDaDemo.Recorrencia> recorrencias = roteiro.recorrencias.stream()
                .collect(Collectors.toMap(RoteiroDaDemo.Recorrencia::ref, Function.identity()));
        Map<String, RoteiroDaDemo.Lancamento> porRef = manuais.stream()
                .collect(Collectors.toMap(RoteiroDaDemo.Lancamento::ref, Function.identity()));
        return roteiro.ocorrencias.stream().filter(o -> porRef.containsKey(o.lancamento()))
                .map(o -> new Alvo(porRef.get(o.lancamento()).data(), porRef.get(o.lancamento()).valor(),
                        recorrencias.get(o.recorrencia()).valorVaria()))
                .toList();
    }

    /** As ocorrências não tratadas da conta perto de hoje (a água atrasada, as de hoje em diante), com o valor previsto. */
    private static List<Alvo> previstas(RoteiroDaDemo roteiro, String conta) {
        LocalDate hoje = roteiro.hoje();
        Set<String> tratadas = roteiro.ocorrencias.stream().map(o -> o.recorrencia() + ":" + o.dataPrevista()).collect(Collectors.toSet());
        List<Alvo> previstas = new ArrayList<>();
        for (RoteiroDaDemo.Recorrencia recorrencia : roteiro.recorrencias) {
            if (!conta.equals(recorrencia.conta())) {
                continue;
            }
            List<LocalDate> datas = new ArrayList<>();
            for (LocalDate dia = hoje.minusDays(40); !dia.isAfter(hoje.plusDays(40)); dia = dia.plusDays(1)) {
                boolean cai = switch (recorrencia.frequencia()) {
                    case "MENSAL" -> dia.getDayOfMonth() == Math.min(recorrencia.dia(), YearMonth.from(dia).lengthOfMonth());
                    case "SEMANAL" -> dia.getDayOfWeek() == DayOfWeek.FRIDAY;
                    default -> dia.equals(recorrencia.comecaEm());
                };
                if (cai && !dia.isBefore(recorrencia.comecaEm())
                        && (recorrencia.terminaEm() == null || !dia.isAfter(recorrencia.terminaEm()))) {
                    datas.add(dia);
                }
            }
            BigDecimal valor = "RECEITA".equals(recorrencia.tipo()) ? recorrencia.valor() : recorrencia.valor().negate();
            datas.stream().filter(dia -> !tratadas.contains(recorrencia.ref() + ":" + dia))
                    .forEach(dia -> previstas.add(new Alvo(dia, valor, recorrencia.valorVaria())));
        }
        return previstas;
    }

    private static boolean parecida(ExemplosDaDemo.Linha linha, Alvo alvo) {
        return linha.valor().signum() == alvo.valor().signum()
                && RecorrenciasNaImportacao.parecida(linha.data(), linha.valor(), alvo.data(), alvo.valor().abs(), alvo.varia());
    }
}
