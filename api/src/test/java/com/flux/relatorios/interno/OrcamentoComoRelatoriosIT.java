package com.flux.relatorios.interno;

import java.util.ArrayList;
import java.util.List;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Decisão 42 da Fatia 07d: o gasto do orçamento é o de Relatórios, mês a mês, nos dados de referência da 06a. */
class OrcamentoComoRelatoriosIT extends RelatoriosBase {

    @Test
    void oGastoDoOrcamentoEODeRelatoriosEmCadaMes() {
        fixarOMesAtual();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        MesDeReferencia referencia = montarOMesDeReferencia(usuario);
        assertThat(api.put(usuario, "/api/orcamento/limites?mes=" + mes(0), "{\"limites\":[{\"categoriaId\":" + referencia.moradia()
                + ",\"limite\":1000.00}]}")).hasStatus(204);

        for (int atras = 4; atras >= 0; atras--) {
            JsonNode relatorio = relatorio(usuario, mes(atras));
            JsonNode orcamento = json(api.get(usuario, "/api/orcamento?mes=" + mes(atras)));
            assertThat(orcamento.get("mes").asString()).isEqualTo(mes(atras));
            assertThat(orcamento.get("despesasDoMes").decimalValue().toPlainString())
                    .isEqualTo(relatorio.get("despesas").get("valor").decimalValue().toPlainString());
            assertThat(gastosDoOrcamento(orcamento)).as(mes(atras)).containsExactlyInAnyOrderElementsOf(gastosDeRelatorios(relatorio));
        }
        JsonNode atual = json(api.get(usuario, "/api/orcamento?mes=" + mes(0)));
        assertThat(gastosDoOrcamento(atual)).containsExactlyInAnyOrder("Moradia 1260.50", "Alimentação 100.00",
                "Sem categoria 25.00", "Lazer (arquivada) 10.00");
        assertThat(subcategorias(atual.get("categorias").get(0).get("subcategorias")))
                .containsExactlyInAnyOrderElementsOf(subcategorias(porNome(relatorio(usuario, mes(0)).get("categorias"), "Moradia")
                        .get("subcategorias")));
        assertThat(subcategorias(atual.get("categorias").get(0).get("subcategorias")))
                .containsExactly("Aluguel 1200.00", "Direto em Moradia 60.50");
    }

    /** As linhas (o gasto da principal ou da subcategoria com limite) e o que fica fora, como "{nome} {valor}". */
    private static List<String> gastosDoOrcamento(JsonNode orcamento) {
        List<String> gastos = new ArrayList<>();
        orcamento.get("categorias").valueStream().forEach(linha -> gastos.add(linha.get("nome").asString()
                + (linha.get("arquivada").asBoolean() ? " (arquivada)" : "") + " " + linha.get("gasto").decimalValue().toPlainString()));
        orcamento.get("fora").get("categorias").valueStream().forEach(item -> gastos.add(item.get("nome").asString()
                + (item.get("arquivada").asBoolean() ? " (arquivada)" : "") + " " + item.get("valor").decimalValue().toPlainString()));
        return gastos;
    }

    /** As principais com gasto no mês (as da média com zero no mês ficam de fora). */
    private static List<String> gastosDeRelatorios(JsonNode relatorio) {
        return relatorio.get("categorias").valueStream().filter(categoria -> categoria.get("valor").decimalValue().signum() > 0)
                .map(categoria -> categoria.get("nome").asString() + (categoria.get("arquivada").asBoolean() ? " (arquivada)" : "") + " "
                        + categoria.get("valor").decimalValue().toPlainString()).toList();
    }

    private static List<String> subcategorias(JsonNode linhas) {
        return linhas.valueStream()
                .filter(linha -> (linha.has("gasto") ? linha.get("gasto") : linha.get("valor")).decimalValue().signum() > 0)
                .map(linha -> linha.get("nome").asString() + " "
                        + (linha.has("gasto") ? linha.get("gasto") : linha.get("valor")).decimalValue().toPlainString()).toList();
    }

    private static JsonNode porNome(JsonNode categorias, String nome) {
        return categorias.valueStream().filter(categoria -> categoria.get("nome").asString().equals(nome)).findFirst().orElseThrow();
    }
}
