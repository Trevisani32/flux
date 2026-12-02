package com.flux.orcamento.interno;

import java.util.List;
import java.util.Set;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static com.flux.suporte.ApiDeTeste.conta;
import static org.assertj.core.api.Assertions.assertThat;

class IsolamentoDoOrcamentoIT extends OrcamentoBase {

    @Test
    void oUsuarioBNaoVeNemUsaOOrcamentoDeA() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuarioA = usuariosDeTeste.criar();
        montarNovembro(usuarioA);
        UsuarioDeTeste usuarioB = usuariosDeTeste.criar();
        api.idCriado(api.post(usuarioB, "/api/contas", conta("Conta B", "CORRENTE", "100.00", "2026-11-01", "null")));
        long moradiaDeA = idDaCategoria(usuarioA, "Moradia");

        JsonNode deB = orcamento(usuarioB, "2026-11");
        assertThat(List.of(deB.get("resumo").isNull() + "", deB.get("categorias").size() + "", texto(deB.get("fora").get("total")),
                texto(deB.get("despesasDoMes")), deB.get("copia").isNull() + "")).containsExactly("true", "0", "0.00", "0.00", "true");
        assertThat(api.put(usuarioB, "/api/orcamento/limites?mes=2026-11", "{\"limites\":[{\"categoriaId\":" + moradiaDeA
                + ",\"limite\":10}]}")).hasStatus(422).bodyJson().extractingPath("detail").isEqualTo("Categoria não encontrada.");
        assertThat(api.acao(usuarioB, "/api/orcamento/copia?mes=2026-12")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Não há orçamento antes deste mês para copiar.");
        JsonNode limitesDeB = exato(api.get(usuarioB, "/api/orcamento/limites?mes=2026-11"));
        Set<Long> categoriasDeB = Set.copyOf(jdbc.queryForList("select id from categorias where usuario_id = ?", Long.class,
                usuarioB.id()));
        assertThat(limitesDeB.get("categorias").valueStream().map(item -> item.get("nome").asString()).toList()).containsExactly(
                "Alimentação", "Delivery", "Mercado", "Restaurante", "Assinaturas", "Compras", "Educação", "Impostos e taxas", "Lazer",
                "Moradia", "Aluguel", "Condomínio", "Contas da casa", "Outras despesas", "Saúde", "Transporte", "App de transporte",
                "Combustível", "Transporte público");
        assertThat(limitesDeB.get("categorias").valueStream().map(item -> item.get("id").asLong()).toList())
                .allMatch(categoriasDeB::contains);
        assertThat(limitesDeB.get("categorias").valueStream().filter(item -> !item.get("limite").isNull()).toList()).isEmpty();
        assertThat(contar("orcamentos", usuarioA)).isEqualTo(9);
        assertThat(contar("orcamentos", usuarioB)).isZero();
        assertThat(resumo(orcamento(usuarioA, "2026-11").get("resumo")))
                .isEqualTo("9 7250.00 6918.35 686.10 95.4 PERTO 331.65 0.00 354.45 4 2");
    }

    @Test
    void excluirOUsuarioApagaOsLimitesDele() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuarioA = usuariosDeTeste.criar();
        montarNovembro(usuarioA);
        UsuarioDeTeste usuarioB = usuariosDeTeste.criar();
        assertThat(salvar(usuarioB, "2026-11", "Lazer=50.00")).hasStatus(204);

        assertThat(mvc.delete().uri("/api/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuarioA.tokenAcesso())
                .contentType(MediaType.APPLICATION_JSON).content("{\"senhaAtual\":\"" + usuarioA.senha() + "\"}")).hasStatus(204);

        assertThat(contar("orcamentos", usuarioA)).isZero();
        assertThat(contar("orcamentos", usuarioB)).isEqualTo(1);
    }
}
