package com.flux.demo.interno;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.flux.cartoes.CalendarioDoCartao;
import org.junit.jupiter.api.Test;

class RoteiroDaDemoTest {

    private static List<LocalDate> datas() {
        List<LocalDate> datas = new ArrayList<>();
        for (LocalDate dia = LocalDate.of(2027, 1, 1); dia.getYear() == 2027; dia = dia.plusDays(1)) {
            datas.add(dia);
        }
        datas.add(LocalDate.of(2028, 2, 29));
        datas.add(LocalDate.of(2026, 12, 2));
        return datas;
    }

    @Test
    void mesmaDataDaOMesmoRoteiro() {
        RoteiroDaDemo um = RoteiroDaDemo.para(LocalDate.of(2026, 12, 2));
        RoteiroDaDemo outro = RoteiroDaDemo.para(LocalDate.of(2026, 12, 2));
        assertThat(outro.lancamentos).isEqualTo(um.lancamentos);
        assertThat(outro.ocorrencias).isEqualTo(um.ocorrencias);
        assertThat(outro.recorrencias).isEqualTo(um.recorrencias);
        assertThat(outro.orcamentos).isEqualTo(um.orcamentos);
        assertThat(List.copyOf(outro.faturas.values())).isEqualTo(List.copyOf(um.faturas.values()));
    }

    @Test
    void todoDiaDe2027EO29DeFevereiroCumpremAsRegras() {
        for (LocalDate hoje : datas()) {
            conferir(RoteiroDaDemo.para(hoje), hoje);
        }
    }

    private static void conferir(RoteiroDaDemo roteiro, LocalDate hoje) {
        String quando = "hoje=" + hoje;
        DatasDaDemo datas = roteiro.datas;
        assertThat(datas.inicio()).as(quando).isEqualTo(hoje.minusMonths(12).withDayOfMonth(1));
        // Os cartões: dias de 1 a 28, datas padrão do calendário, uma fechada a pagar (Lua) e uma aberta (Sol).
        for (RoteiroDaDemo.Cartao cartao : roteiro.cartoes) {
            assertThat(cartao.diaFechamento()).as(quando).isBetween(1, 28);
            assertThat(cartao.diaVencimento()).as(quando).isBetween(1, 28);
            assertThat(CalendarioDoCartao.diasValidos(cartao.diaFechamento(), cartao.diaVencimento())).as(quando).isTrue();
            CalendarioDoCartao calendario = new CalendarioDoCartao(cartao.diaFechamento(), cartao.diaVencimento());
            roteiro.faturas.values().stream().filter(f -> f.cartao().equals(cartao.ref())).forEach(fatura -> {
                assertThat(calendario.padrao(fatura.mes())).as(quando + " " + fatura.ref())
                        .isEqualTo(new CalendarioDoCartao.Datas(fatura.fechamento(), fatura.vencimento()));
            });
            roteiro.compras.stream().filter(c -> c.cartao().equals(cartao.ref())).forEach(compra -> assertThat(
                    roteiro.mesDaFatura(cartao.ref(), compra.data())).as(quando).isEqualTo(calendario.mesPadrao(compra.data())));
        }
        RoteiroDaDemo.Fatura lua = roteiro.faturas.get("lua:" + datas.lua().mes());
        assertThat(lua).as(quando).isNotNull();
        assertThat(lua.fechamento()).as(quando).isBeforeOrEqualTo(hoje.minusDays(5));
        assertThat(lua.vencimento()).as(quando).isAfterOrEqualTo(hoje.plusDays(3)).isBefore(datas.seguroDoCarro());
        assertThat(roteiro.totalDaFatura(lua.ref())).as(quando).isPositive();
        assertThat(roteiro.lancamentos.stream().anyMatch(l -> lua.ref().equals(l.faturaPaga()))).as(quando).isFalse();
        RoteiroDaDemo.Fatura sol = roteiro.faturas.get("sol:" + datas.sol().mes());
        assertThat(sol).as(quando).isNotNull();
        assertThat(sol.fechamento()).as(quando).isAfter(hoje).isBeforeOrEqualTo(hoje.plusDays(4));
        RoteiroDaDemo.Fatura solAnterior = roteiro.faturas.get("sol:" + datas.sol().mes().minusMonths(1));
        assertThat(solAnterior.fechamento()).as(quando).isBefore(hoje);
        // Toda fatura vencida antes de hoje está paga (ou paga fora: só a do Sol do mês 8); nenhuma outra.
        for (RoteiroDaDemo.Fatura fatura : roteiro.faturas.values()) {
            long pagamentos = roteiro.lancamentos.stream().filter(l -> fatura.ref().equals(l.faturaPaga())).count();
            boolean venceu = fatura.vencimento().isBefore(hoje);
            assertThat(pagamentos + (fatura.pagaForaEm() != null ? 1 : 0)).as(quando + " " + fatura.ref()).isEqualTo(venceu ? 1 : 0);
        }
        // A janela: nada depois de hoje, menos o seguro residencial e as parcelas das faturas futuras.
        for (RoteiroDaDemo.Lancamento lancamento : roteiro.lancamentos) {
            assertThat(lancamento.data()).as(quando).isAfterOrEqualTo(datas.inicio());
            if (lancamento.data().isAfter(hoje)) {
                assertThat(lancamento.fatura() != null || lancamento.descricao().equals("Seguro residencial Fictício"))
                        .as(quando + " " + lancamento).isTrue();
            }
        }
        assertThat(roteiro.lancamentos).as(quando)
                .anyMatch(l -> l.descricao().equals("Seguro residencial Fictício") && l.data().equals(YearMonth.from(hoje).atEndOfMonth()));
        assertThat(roteiro.lancamentos).as(quando)
                .anyMatch(l -> l.descricao().equals("Freelance Fictício") && l.data().equals(hoje.withDayOfMonth(1)));
        assertThat(roteiro.lancamentos).as(quando).anyMatch(l -> l.descricao().equals("Mercado Bom Preço") && l.data().equals(hoje));
        assertThat(roteiro.lancamentos).as(quando).anyMatch(l -> l.descricao().equals("Padaria Pão Quente") && l.data().equals(hoje));
        // Unicidades do banco.
        assertThat(semRepetir(roteiro.lancamentos.stream().filter(l -> l.chave() != null).map(l -> l.chave()))).as(quando).isTrue();
        assertThat(semRepetir(roteiro.lancamentos.stream().filter(l -> l.compra() != null).map(l -> l.compra() + "#" + l.numeroParcela())))
                .as(quando).isTrue();
        assertThat(semRepetir(roteiro.ocorrencias.stream().map(o -> o.recorrencia() + "#" + o.periodo()))).as(quando).isTrue();
        assertThat(semRepetir(roteiro.ocorrencias.stream().filter(o -> o.lancamento() != null)
                .map(o -> o.lancamento()))).as(quando).isTrue();
        assertThat(semRepetir(roteiro.ocorrencias.stream().filter(o -> o.compra() != null).map(o -> o.compra()))).as(quando).isTrue();
        // A confirmar: nada atrasado nos 60 dias, menos a água de 3 dias atrás; o Spotify previsto hoje.
        Map<String, Set<LocalDate>> tratadas = new HashMap<>();
        roteiro.ocorrencias.forEach(o -> tratadas.computeIfAbsent(o.recorrencia(), r -> new HashSet<>()).add(o.dataPrevista()));
        List<String> atrasadas = new ArrayList<>();
        for (RoteiroDaDemo.Recorrencia recorrencia : roteiro.recorrencias) {
            if ("antiga".equals(recorrencia.conta())) {
                continue;
            }
            for (LocalDate data : ocorrencias(recorrencia, hoje.minusDays(60), hoje.minusDays(1))) {
                if (!tratadas.getOrDefault(recorrencia.ref(), Set.of()).contains(data)) {
                    atrasadas.add(recorrencia.ref() + "@" + data);
                }
            }
            for (LocalDate data : ocorrencias(recorrencia, hoje, hoje)) {
                assertThat(tratadas.getOrDefault(recorrencia.ref(), Set.of())).as(quando).doesNotContain(data);
            }
        }
        assertThat(atrasadas).as(quando).containsExactly("agua@" + hoje.minusDays(3));
        RoteiroDaDemo.Recorrencia spotify = roteiro.recorrencias.stream().filter(r -> r.ref().equals("spotify")).findFirst().orElseThrow();
        assertThat(ocorrencias(spotify, hoje, hoje)).as(quando).containsExactly(hoje);
        // Orçamento do mês: Alimentação perto, Delivery passou, os outros abaixo de 80%.
        YearMonth mes = YearMonth.from(hoje);
        assertThat(roteiro.orcamentos).as(quando).filteredOn(o -> o.mes().equals(mes))
                .extracting(RoteiroDaDemo.Orcamento::categoria).contains("Alimentação", "Alimentação/Delivery");
        for (RoteiroDaDemo.Orcamento orcamento : roteiro.orcamentos) {
            assertThat(orcamento.limite()).as(quando).isPositive();
            if (!orcamento.mes().equals(mes)) {
                continue;
            }
            BigDecimal percentual = roteiro.gasto(mes, orcamento.categoria()).multiply(BigDecimal.valueOf(1000))
                    .divide(orcamento.limite(), 0, RoundingMode.HALF_UP);
            switch (orcamento.categoria()) {
                case "Alimentação" -> assertThat(percentual).as(quando).isBetween(BigDecimal.valueOf(800), BigDecimal.valueOf(999));
                case "Alimentação/Delivery" -> assertThat(percentual).as(quando).isGreaterThan(BigDecimal.valueOf(1000));
                default -> assertThat(percentual).as(quando + " " + orcamento.categoria()).isLessThan(BigDecimal.valueOf(800));
            }
        }
        // A projeção: o seguro deixa Banco Aurora negativo na véspera, pela estimativa.
        BigDecimal seguro = roteiro.recorrencias.stream().filter(r -> r.ref().equals("seguro")).findFirst().orElseThrow().valor();
        assertThat(roteiro.saldoDeAuroraNaVesperaSemOSeguro().subtract(seguro)).as(quando).isLessThanOrEqualTo(BigDecimal.valueOf(-500));
        // Os limites do Flux.
        Map<YearMonth, Integer> porMes = new HashMap<>();
        roteiro.lancamentos.forEach(l -> porMes.merge(YearMonth.from(l.data()), 1, Integer::sum));
        assertThat(porMes.values()).as(quando).allMatch(quantidade -> quantidade < 1000);
        assertThat(roteiro.recorrencias).as(quando).hasSize(14);
        assertThat(roteiro.regras).as(quando).hasSize(8);
        assertThat(roteiro.importacoes).as(quando).hasSize(4);
        assertThat(roteiro.importacoes).as(quando).allMatch(i -> i.importadas() > 0);
    }

    private static boolean semRepetir(Stream<String> valores) {
        List<String> lista = valores.toList();
        return new HashSet<>(lista).size() == lista.size();
    }

    /** As datas das ocorrências entre {@code de} e {@code ate}, pela regra da 07a. */
    private static List<LocalDate> ocorrencias(RoteiroDaDemo.Recorrencia recorrencia, LocalDate de, LocalDate ate) {
        List<LocalDate> datas = new ArrayList<>();
        for (LocalDate dia = de; !dia.isAfter(ate); dia = dia.plusDays(1)) {
            boolean dentro = !dia.isBefore(recorrencia.comecaEm())
                    && (recorrencia.terminaEm() == null || !dia.isAfter(recorrencia.terminaEm()));
            boolean cai = switch (recorrencia.frequencia()) {
                case "MENSAL" -> dia.getDayOfMonth() == Math.min(recorrencia.dia(), YearMonth.from(dia).lengthOfMonth());
                case "SEMANAL" -> dia.getDayOfWeek() == DayOfWeek.FRIDAY;
                default -> dia.getMonth() == recorrencia.comecaEm().getMonth()
                        && dia.getDayOfMonth() == recorrencia.comecaEm().getDayOfMonth();
            };
            if (dentro && cai) {
                datas.add(dia);
            }
        }
        return datas;
    }
}
