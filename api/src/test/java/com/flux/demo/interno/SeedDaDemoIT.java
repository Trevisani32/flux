package com.flux.demo.interno;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.flux.suporte.IntegracaoBase;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** O roteiro gravado por SQL fecha com as telas, em datas que viram mês, ano e fevereiro. */
class SeedDaDemoIT extends IntegracaoBase {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void apagarAsDemonstracoes() {
        jdbc.update("DELETE FROM usuarios WHERE demo_expira_em IS NOT NULL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"hoje", "2027-01-01", "2027-01-31", "2027-03-01", "2027-06-15", "2027-12-31", "2028-02-29"})
    void aDemonstracaoFechaComAsTelasEEncerraSemSobras(String dia) {
        LocalDate hoje = "hoje".equals(dia) ? LocalDate.now(FUSO) : LocalDate.parse(dia);
        if (!"hoje".equals(dia)) {
            relogioDeTeste.avancar(Duration.between(Instant.now(), hoje.atTime(12, 0).atZone(FUSO).toInstant()));
        }
        RoteiroDaDemo roteiro = RoteiroDaDemo.para(hoje);

        MvcTestResult resposta = mvc.post().uri("/api/auth/demo")
                .with(r -> { r.setRemoteAddr("10.8.0.1"); return r; }).contentType(MediaType.APPLICATION_JSON).content("{}").exchange();
        assertThat(resposta).hasStatus(200);
        JsonNode sessao = api.json(resposta);
        long id = sessao.get("usuario").get("id").asLong();
        UsuarioDeTeste demo = new UsuarioDeTeste(id, sessao.get("usuario").get("email").asString(), null,
                sessao.get("tokenAcesso").asString());

        Map<String, Long> antes = linhasPorTabela(id);
        assertThat(antes).containsOnlyKeys("cartoes", "categorias", "compras", "contas", "faturas", "importacoes", "lancamentos",
                "ocorrencias_tratadas", "orcamentos", "perfis_csv", "recorrencias", "regras_categorizacao", "tokens_email",
                "tokens_renovacao", "transferencias").containsEntry("tokens_email", 0L);
        assertThat(antes).allSatisfy((tabela, linhas) -> {
            if (!"tokens_email".equals(tabela)) {
                assertThat(linhas).as(tabela).isPositive();
            }
        });

        // Contas = projeção (o saldo de hoje de cada conta escolhida)
        JsonNode contas = api.json(api.get(demo, "/api/contas"));
        Map<Long, String> saldos = new HashMap<>();
        contas.get("ativas").valueStream()
                .forEach(c -> saldos.put(c.get("id").asLong(), c.get("saldoAtual").decimalValue().toPlainString()));
        assertThat(contas.get("ativas").size()).isEqualTo(4);
        assertThat(contas.get("arquivadas").size()).isEqualTo(1);
        JsonNode projecao = api.json(api.get(demo, "/api/projecao"));
        assertThat(projecao.get("porConta").size()).isPositive();
        projecao.get("porConta").valueStream().forEach(c -> assertThat(c.get("hoje").decimalValue().toPlainString())
                .as(c.get("nome").asString()).isEqualTo(saldos.get(c.get("contaId").asLong())));

        // Relatórios = Lançamentos, mês a mês
        for (int k = 0; k <= 12; k++) {
            YearMonth mes = roteiro.mes(k);
            JsonNode relatorio = api.json(api.get(demo, "/api/relatorios/mes?mes=" + mes));
            JsonNode totais = api.json(api.get(demo, "/api/lancamentos?mes=" + mes + "&previstos=false")).get("totais");
            assertThat(relatorio.get("receitas").get("valor").decimalValue()).as("receitas " + mes)
                    .isEqualByComparingTo(totais.get("entradas").decimalValue());
            assertThat(relatorio.get("despesas").get("valor").decimalValue()).as("despesas " + mes)
                    .isEqualByComparingTo(totais.get("saidas").decimalValue().negate());
        }

        // Orçamento do mês = Relatórios, com uma linha perto e uma acima
        JsonNode orcamento = api.json(api.get(demo, "/api/orcamento"));
        JsonNode relatorioAtual = api.json(api.get(demo, "/api/relatorios/mes"));
        BigDecimal despesas = relatorioAtual.get("despesas").get("valor").decimalValue();
        assertThat(orcamento.get("despesasDoMes").decimalValue()).isEqualByComparingTo(despesas);
        assertThat(orcamento.get("resumo").get("gasto").decimalValue().add(orcamento.get("fora").get("total").decimalValue()))
                .isEqualByComparingTo(despesas);
        assertThat(orcamento.get("resumo").get("perto").asInt()).isEqualTo(1);
        assertThat(orcamento.get("resumo").get("acima").asInt()).isZero();
        JsonNode alimentacao = orcamento.get("categorias").valueStream().filter(l -> l.get("nome").asString().equals("Alimentação"))
                .findFirst().orElseThrow();
        assertThat(alimentacao.get("nivel").asString()).isEqualTo("PERTO");
        assertThat(alimentacao.get("subcategorias").valueStream().filter(l -> l.get("nome").asString().equals("Delivery"))
                .map(l -> l.get("nivel").asString())).containsExactly("PASSOU");
        assertThat(api.json(api.get(demo, "/api/orcamento?mes=" + roteiro.mes(10))).get("resumo").get("limites").asInt()).isEqualTo(9);

        // Faturas: o total da tela é o do roteiro; Lua fechada, Sol aberta, as vencidas pagas (a do Sol do mês 8, fora)
        Map<String, Long> cartoes = new HashMap<>();
        api.json(api.get(demo, "/api/cartoes")).get("ativos").valueStream()
                .forEach(c -> cartoes.put(c.get("nome").asString(), c.get("id").asLong()));
        for (RoteiroDaDemo.Fatura fatura : roteiro.faturas.values()) {
            long cartaoId = cartoes.get("sol".equals(fatura.cartao()) ? "Cartão Sol" : "Cartão Lua");
            JsonNode tela = api.json(api.get(demo, "/api/cartoes/{c}/faturas/{m}", cartaoId, fatura.mes()));
            assertThat(tela.get("total").decimalValue()).as(fatura.ref()).isEqualByComparingTo(roteiro.totalDaFatura(fatura.ref()));
            if (fatura.pagaForaEm() != null) {
                assertThat(tela.get("pagaFora").asBoolean()).as(fatura.ref()).isTrue();
            } else if (fatura.vencimento().isBefore(hoje)) {
                assertThat(tela.get("situacao").asString()).as(fatura.ref()).isEqualTo("PAGA");
                assertThat(tela.get("pendente").decimalValue()).as(fatura.ref()).isZero();
            }
        }
        assertThat(api.json(api.get(demo, "/api/cartoes/{c}/faturas/{m}", cartoes.get("Cartão Lua"), roteiro.datas.lua().mes()))
                .get("situacao").asString()).isEqualTo("FECHADA");
        assertThat(api.json(api.get(demo, "/api/cartoes/{c}/faturas/{m}", cartoes.get("Cartão Sol"), roteiro.datas.sol().mes()))
                .get("situacao").asString()).isEqualTo("ABERTA");

        // O aviso da projeção e o "A confirmar"
        assertThat(api.json(api.get(demo, "/api/projecao/aviso")).get("contas").valueStream().map(c -> c.get("contaNome").asString()))
                .contains("Banco Aurora");
        JsonNode aConfirmar = api.json(api.get(demo, "/api/recorrencias/a-confirmar"));
        assertThat(aConfirmar.get("ocorrencias").valueStream().filter(o -> o.get("atrasada").asBoolean())
                .map(o -> o.get("descricao").asString() + " " + o.get("data").asString()))
                .containsExactly("Conta de água Fictícia " + hoje.minusDays(3));
        assertThat(aConfirmar.get("ocorrencias").valueStream()
                .filter(o -> o.get("descricao").asString().equals("Spotify Fictício") && o.get("data").asString().equals(hoje.toString())))
                .hasSize(1);

        // Desfazer a importação de novembro (mês 11) funciona sobre as linhas do roteiro
        List<String> nomes = new ArrayList<>();
        Long novembro = null;
        for (JsonNode importacao : api.json(api.get(demo, "/api/importacoes")).valueStream().toList()) {
            nomes.add(importacao.get("nomeArquivo").asString());
            if (importacao.get("nomeArquivo").asString().equals("extrato-aurora-" + RoteiroDaDemo.nomeDoMes(roteiro.mes(11)) + ".ofx")) {
                novembro = importacao.get("id").asLong();
            }
        }
        assertThat(nomes).hasSize(4);
        assertThat(api.acao(demo, "/api/importacoes/{id}/desfazer", novembro)).hasStatus(200);

        // Exportar sem senha
        MvcTestResult exportacao = mvc.post().uri("/api/minha-conta/exportacao")
                .header("Authorization", "Bearer " + demo.tokenAcesso()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"formato\":\"JSON\"}").exchange();
        assertThat(exportacao).hasStatus(200);

        // Encerrar apaga tudo, em cascata
        assertThat(api.acao(demo, "/api/demo/encerrar")).hasStatus(204);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE id = ?", Long.class, id)).isZero();
        assertThat(linhasPorTabela(id)).containsOnlyKeys(antes.keySet())
                .allSatisfy((tabela, linhas) -> assertThat(linhas).as(tabela).isZero());
    }

    private Map<String, Long> linhasPorTabela(long usuarioId) {
        Map<String, Long> linhas = new java.util.TreeMap<>();
        for (String tabela : jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name = 'usuario_id' ORDER BY 1""", String.class)) {
            linhas.put(tabela, jdbc.queryForObject("SELECT count(*) FROM " + tabela + " WHERE usuario_id = ?", Long.class, usuarioId));
        }
        return linhas;
    }
}
