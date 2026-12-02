package com.flux.orcamento.interno;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.flux.categorias.CategoriaResumo;
import com.flux.lancamentos.LancamentosDoOrcamento.DespesaDaCategoria;
import com.flux.orcamento.interno.dto.OrcamentoResponse.CategoriaFora;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Linha;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Resumo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CalculoDoOrcamentoTest {

    private static final List<CategoriaResumo> CATEGORIAS = List.of(
            new CategoriaResumo(1L, "Alimentação", "DESPESA", null, null, false),
            new CategoriaResumo(11L, "Delivery", "DESPESA", 1L, "Alimentação", false),
            new CategoriaResumo(12L, "Mercado", "DESPESA", 1L, "Alimentação", false),
            new CategoriaResumo(13L, "Restaurante", "DESPESA", 1L, "Alimentação", true),
            new CategoriaResumo(2L, "Lazer", "DESPESA", null, null, false),
            new CategoriaResumo(3L, "Educação", "DESPESA", null, null, false),
            new CategoriaResumo(4L, "Viagens", "DESPESA", null, null, true),
            new CategoriaResumo(5L, "Salário", "RECEITA", null, null, false));

    @Test
    void oPercentualTemUmaCasaHalfUpEONivelSaiDoMostrado() {
        List<String> resultados = new ArrayList<>();
        for (String gasto : List.of("0.00", "799.49", "799.50", "999.49", "999.50", "1000.00", "1000.01")) {
            resultados.add(gasto + " " + linha(montar(Map.of(2L, "1000.00"), Map.of(2L, gasto), Map.of()).linhas().getFirst()));
        }
        resultados.add("712.40 " + linha(montar(Map.of(2L, "800.00"), Map.of(2L, "712.40"), Map.of()).linhas().getFirst()));

        assertThat(resultados).containsExactly(
                "0.00 Lazer 1000.00 0.00 0.00 0.0 DENTRO 1000.00 0.00 -",
                "799.49 Lazer 1000.00 799.49 0.00 79.9 DENTRO 200.51 0.00 -",
                "799.50 Lazer 1000.00 799.50 0.00 80.0 PERTO 200.50 0.00 -",
                "999.49 Lazer 1000.00 999.49 0.00 99.9 PERTO 0.51 0.00 -",
                "999.50 Lazer 1000.00 999.50 0.00 100.0 PASSOU 0.50 0.00 -",
                "1000.00 Lazer 1000.00 1000.00 0.00 100.0 PASSOU 0.00 0.00 -",
                "1000.01 Lazer 1000.00 1000.01 0.00 100.0 PASSOU 0.00 0.01 -",
                "712.40 Lazer 800.00 712.40 0.00 89.1 PERTO 87.60 0.00 -");
        List<String> resumos = new ArrayList<>();
        for (String gasto : List.of("999.50", "1000.00", "1000.01")) {
            resumos.add(resumo(montar(Map.of(2L, "1000.00"), Map.of(2L, gasto), Map.of()).resumo()));
        }
        assertThat(resumos).containsExactly(
                "1 1000.00 999.50 0.00 100.0 PASSOU 0.50 0.00 - 1 0",
                "1 1000.00 1000.00 0.00 100.0 PASSOU 0.00 0.00 - 1 0",
                "1 1000.00 1000.01 0.00 100.0 PASSOU 0.00 0.01 - 0 1");
    }

    @Test
    void aSubcategoriaComLimiteDentroDaPrincipalNaoContaDuasVezes() {
        CalculoDoOrcamento.Montagem montagem = montar(Map.of(1L, "1500.00", 11L, "200.00"),
                Map.of(11L, "250.00", 12L, "930.20", 13L, "12.00", 1L, "50.00"), Map.of());

        assertThat(resumo(montagem.resumo())).isEqualTo("2 1500.00 1242.20 0.00 82.8 PERTO 257.80 0.00 - 1 0");
        assertThat(montagem.linhas().stream().map(CalculoDoOrcamentoTest::linha).toList())
                .containsExactly("Alimentação 1500.00 1242.20 0.00 82.8 PERTO 257.80 0.00 -");
        assertThat(montagem.linhas().getFirst().subcategorias().stream().map(CalculoDoOrcamentoTest::linha).toList()).containsExactly(
                "Delivery 200.00 250.00 0.00 125.0 PASSOU 0.00 50.00 -",
                "Mercado - 930.20 0.00 - - - - -",
                "Direto em Alimentação - 50.00 0.00 - - - - -",
                "Restaurante (arquivada) - 12.00 0.00 - - - - -");
        assertThat(fora(montagem)).isEmpty();
        assertThat(montagem.fora().total().toPlainString()).isEqualTo("0.00");
        assertThat(montagem.despesas().toPlainString()).isEqualTo("1242.20");
        assertThat(CalculoDoOrcamento.orcado(CATEGORIAS, limites(Map.of(1L, "1500.00", 11L, "200.00"))).toPlainString())
                .isEqualTo("1500.00");
    }

    @Test
    void aSubcategoriaComLimiteSemLimiteNaPrincipalViraLinhaEORestoFicaFora() {
        CalculoDoOrcamento.Montagem montagem = montar(Map.of(11L, "200.00"),
                Map.of(11L, "250.00", 12L, "930.20", 13L, "12.00", 1L, "50.00"), Map.of());

        assertThat(resumo(montagem.resumo())).isEqualTo("1 200.00 250.00 0.00 125.0 PASSOU 0.00 50.00 - 0 1");
        assertThat(montagem.linhas().stream().map(CalculoDoOrcamentoTest::linha).toList())
                .containsExactly("Alimentação › Delivery 200.00 250.00 0.00 125.0 PASSOU 0.00 50.00 -");
        assertThat(montagem.linhas().getFirst().subcategorias()).isEmpty();
        assertThat(fora(montagem)).containsExactly("1 Alimentação 992.20");
        assertThat(montagem.fora().total().toPlainString()).isEqualTo("992.20");
        assertThat(montagem.despesas().toPlainString()).isEqualTo("1242.20");
        assertThat(CalculoDoOrcamento.orcado(CATEGORIAS, limites(Map.of(11L, "200.00"))).toPlainString()).isEqualTo("200.00");
    }

    @Test
    void oPrevistoSoPassaQuandoOGastoMaisOPrevistoPassaDoLimite() {
        List<String> resultados = new ArrayList<>();
        for (String[] caso : List.of(new String[] {"2480.00", "120.00"}, new String[] {"2480.00", "120.01"},
                new String[] {"700.00", "50.00"}, new String[] {"700.00", "0.00"})) {
            resultados.add(linha(montar(Map.of(2L, "2600.00"), Map.of(2L, caso[0]), Map.of(2L, caso[1])).linhas().getFirst()));
        }

        assertThat(resultados).containsExactly(
                "Lazer 2600.00 2480.00 120.00 95.4 PERTO 120.00 0.00 -",
                "Lazer 2600.00 2480.00 120.01 95.4 PERTO 120.00 0.00 0.01",
                "Lazer 2600.00 700.00 50.00 26.9 DENTRO 1900.00 0.00 -",
                "Lazer 2600.00 700.00 0.00 26.9 DENTRO 1900.00 0.00 -");
        CalculoDoOrcamento.Montagem passou = montar(Map.of(2L, "600.00"), Map.of(2L, "700.00"), Map.of(2L, "50.00"));
        assertThat(linha(passou.linhas().getFirst())).isEqualTo("Lazer 600.00 700.00 50.00 116.7 PASSOU 0.00 100.00 150.00");
        assertThat(resumo(passou.resumo())).isEqualTo("1 600.00 700.00 50.00 116.7 PASSOU 0.00 100.00 150.00 0 1");
    }

    @Test
    void aOrdemDasLinhasEDeFora() {
        CalculoDoOrcamento.Montagem montagem = montar(Map.of(2L, "400.00", 3L, "450.00", 4L, "100.00", 11L, "1000.00"),
                Map.of(4L, "10.00", 11L, "100.00", 12L, "40.00", 5L, "0.00"), Map.of());

        assertThat(montagem.linhas().stream().map(CalculoDoOrcamentoTest::linha).toList()).containsExactly(
                "Alimentação › Delivery 1000.00 100.00 0.00 10.0 DENTRO 900.00 0.00 -",
                "Viagens (arquivada) 100.00 10.00 0.00 10.0 DENTRO 90.00 0.00 -",
                "Educação 450.00 0.00 0.00 0.0 DENTRO 450.00 0.00 -",
                "Lazer 400.00 0.00 0.00 0.0 DENTRO 400.00 0.00 -");
        assertThat(fora(montagem)).containsExactly("1 Alimentação 40.00");
    }

    @Test
    void semLimiteNaoHaResumoETodoOGastoFicaFora() {
        Map<Long, String> gastos = new HashMap<>(Map.of(1L, "50.00", 12L, "930.20", 4L, "98.00"));
        CalculoDoOrcamento.Montagem montagem = montarCompleto(Map.of(), gastos, Map.of(), "98.00");

        assertThat(montagem.resumo()).isNull();
        assertThat(montagem.linhas()).isEmpty();
        assertThat(fora(montagem)).containsExactly("1 Alimentação 980.20", "- Sem categoria 98.00", "4 Viagens (arquivada) 98.00");
        assertThat(montagem.fora().total().toPlainString()).isEqualTo("1176.20");
        assertThat(montagem.despesas().toPlainString()).isEqualTo("1176.20");
    }

    private static CalculoDoOrcamento.Montagem montar(Map<Long, String> limites, Map<Long, String> gastos, Map<Long, String> previstos) {
        return montarCompleto(limites, gastos, previstos, null);
    }

    private static CalculoDoOrcamento.Montagem montarCompleto(Map<Long, String> limites, Map<Long, String> gastos,
                                                              Map<Long, String> previstos, String semCategoria) {
        List<DespesaDaCategoria> despesas = new ArrayList<>();
        gastos.forEach((id, valor) -> {
            if (new BigDecimal(valor).signum() > 0) {
                despesas.add(new DespesaDaCategoria(id, new BigDecimal(valor)));
            }
        });
        if (semCategoria != null) {
            despesas.add(new DespesaDaCategoria(null, new BigDecimal(semCategoria)));
        }
        return CalculoDoOrcamento.montar(CATEGORIAS, limites(limites), despesas, limites(previstos));
    }

    private static Map<Long, BigDecimal> limites(Map<Long, String> valores) {
        Map<Long, BigDecimal> limites = new HashMap<>();
        valores.forEach((id, valor) -> limites.put(id, new BigDecimal(valor)));
        return limites;
    }

    private static String linha(Linha linha) {
        String nome = (linha.nomeDaPrincipal() == null ? "" : linha.nomeDaPrincipal() + " › ") + linha.nome()
                + (linha.arquivada() ? " (arquivada)" : "");
        return String.join(" ", nome, texto(linha.limite()), texto(linha.gasto()), texto(linha.previsto()), texto(linha.percentual()),
                linha.nivel() == null ? "-" : linha.nivel().name(), texto(linha.sobra()), texto(linha.passou()),
                texto(linha.passaComPrevisto()));
    }

    private static String resumo(Resumo resumo) {
        return String.join(" ", String.valueOf(resumo.limites()), texto(resumo.orcado()), texto(resumo.gasto()), texto(resumo.previsto()),
                texto(resumo.percentual()), resumo.nivel().name(), texto(resumo.sobra()), texto(resumo.passou()),
                texto(resumo.passaComPrevisto()), String.valueOf(resumo.perto()), String.valueOf(resumo.acima()));
    }

    private static List<String> fora(CalculoDoOrcamento.Montagem montagem) {
        return montagem.fora().categorias().stream().map(CalculoDoOrcamentoTest::fora).toList();
    }

    private static String fora(CategoriaFora item) {
        return (item.id() == null ? "-" : item.id().toString()) + " " + item.nome() + (item.arquivada() ? " (arquivada)" : "") + " "
                + item.valor().toPlainString();
    }

    private static String texto(BigDecimal valor) {
        return valor == null ? "-" : valor.toPlainString();
    }
}
