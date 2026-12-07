package com.flux.demo.interno;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import com.flux.suporte.IntegracaoBase;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fatia 08a, decisão 18: os extratos de exemplo de uma demonstração, baixados, revisados e importados como a tela faz, em datas
 * que viram mês, ano e fevereiro (nos dias 1 a 3, a água atrasada é do mês anterior).
 */
class ExemplosDaDemoIT extends IntegracaoBase {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void apagarAsDemonstracoes() {
        jdbc.update("DELETE FROM usuarios WHERE demo_expira_em IS NOT NULL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"hoje", "2027-01-01", "2027-01-02", "2027-01-03", "2027-01-04", "2027-01-31", "2027-06-15", "2028-02-29"})
    void osExemplosSaoRevisadosEImportadosComoODesenhoDiz(String dia) throws Exception {
        LocalDate hoje = "hoje".equals(dia) ? LocalDate.now(FUSO) : LocalDate.parse(dia);
        if (!"hoje".equals(dia)) {
            relogioDeTeste.avancar(Duration.between(Instant.now(), hoje.atTime(12, 0).atZone(FUSO).toInstant()));
        }
        UsuarioDeTeste demo = criarDemo("10.7.0.1");
        RoteiroDaDemo roteiro = RoteiroDaDemo.para(hoje);

        JsonNode exemplos = api.json(api.get(demo, "/api/demo/exemplos"));
        assertThat(exemplos.size()).isEqualTo(2);
        JsonNode extrato = exemplos.get(0);
        JsonNode fatura = exemplos.get(1);
        long aurora = idPeloNome(demo, "contas", "Banco Aurora");
        long sol = idPeloNome(demo, "cartoes", "Cartão Sol");
        assertThat(resumo(extrato)).isEqualTo("extrato-aurora-" + RoteiroDaDemo.nomeDoMes(YearMonth.from(hoje)) + ".ofx OFX CONTA "
                + aurora + " null Banco Aurora null " + hoje.withDayOfMonth(1) + " " + hoje + " 9");
        assertThat(resumo(fatura)).isEqualTo("fatura-sol-" + RoteiroDaDemo.nomeDoMes(roteiro.datas.sol().mes()) + ".csv CSV CARTAO null "
                + sol + " Cartão Sol " + roteiro.datas.sol().mes() + " " + roteiro.datas.sol().fechamento().minusMonths(1).plusDays(1)
                + " " + hoje + " 14");

        // O OFX: 9 linhas, 5 novas com regra, 2 prováveis duplicadas, 1 ligada à água atrasada e 1 sem regra
        String nomeDoOfx = extrato.get("nome").asString();
        MvcTestResult ofx = api.get(demo, "/api/demo/exemplos/{nome}", nomeDoOfx);
        assertThat(ofx).hasStatus(200);
        assertThat(ofx.getResponse().getContentType()).isEqualTo("application/x-ofx");
        assertThat(ofx.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment;").contains(nomeDoOfx);
        byte[] bytesDoOfx = ofx.getResponse().getContentAsByteArray();
        JsonNode previaDoOfx = api.json(previa(demo, "contaId", aurora, null, nomeDoOfx, bytesDoOfx));
        assertThat(linhas(previaDoOfx)).containsExactlyInAnyOrder(
                "PROVAVEL PIX RECEBIDO FREELANCE",
                "PROVAVEL MERCADO BOM PRECO [regra 1]",
                "NOVA marcada UBER *TRIP [regra 2]",
                "NOVA marcada IFOOD *PEDIDO [regra 5]",
                "NOVA marcada POSTO ESTRELA FICTICIO [regra 3]",
                "NOVA marcada FARMACIA FICTICIA [regra 4]",
                "NOVA marcada MERCADO BOM PRECO [regra 1]",
                "NOVA marcada AGUA E ESGOTO FICTICIO -> Conta de água Fictícia " + hoje.minusDays(3) + " atrasada",
                "NOVA marcada LAVANDERIA FICTICIA");
        assertThat(previaDoOfx.get("dataInicio").asString()).isEqualTo(hoje.withDayOfMonth(1).toString());
        assertThat(previaDoOfx.get("dataFim").asString()).isEqualTo(hoje.toString());
        assertThat(aConfirmar(demo)).contains("Conta de água Fictícia " + hoje.minusDays(3) + " atrasada", "Spotify Fictício " + hoje);
        MvcTestResult importacaoDoOfx = confirmar(demo, pedido("contaId", aurora, previaDoOfx), nomeDoOfx, bytesDoOfx);
        assertThat(importacaoDoOfx).hasStatus(201);
        JsonNode resultadoDoOfx = api.json(importacaoDoOfx);
        assertThat(resultadoDoOfx.get("importadas").asInt()).isEqualTo(7);
        assertThat(resultadoDoOfx.get("desmarcadas").asInt()).isEqualTo(2);
        assertThat(resultadoDoOfx.get("previstosConfirmados").valueStream().map(p -> p.get("descricao").asString()))
                .containsExactly("Conta de água Fictícia");
        assertThat(aConfirmar(demo)).noneMatch(o -> o.endsWith(" atrasada"));

        // O CSV: 14 linhas na fatura aberta, com a parcela do Notebook, uma compra nova em 4 parcelas, um estorno, o pagamento
        // da fatura anterior e o Spotify de hoje ligado à ocorrência
        String nomeDoCsv = fatura.get("nome").asString();
        MvcTestResult csv = api.get(demo, "/api/demo/exemplos/{nome}", nomeDoCsv);
        assertThat(csv).hasStatus(200);
        assertThat(csv.getResponse().getContentType()).isEqualTo("text/csv;charset=UTF-8");
        assertThat(csv.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment;");
        byte[] bytesDoCsv = csv.getResponse().getContentAsByteArray();
        assertThat(new String(bytesDoCsv, StandardCharsets.UTF_8)).startsWith("Data;Descrição;Valor\n");
        String notebook = ExemplosDaDemo.fatura(roteiro).linhas().getFirst().descricao();
        JsonNode previaDoCsv = api.json(previa(demo, "cartaoId", sol, fatura.get("fatura").asString(), nomeDoCsv, bytesDoCsv));
        assertThat(previaDoCsv.get("fatura").get("mes").asString()).isEqualTo(roteiro.datas.sol().mes().toString());
        assertThat(previaDoCsv.get("fatura").get("situacao").asString()).isEqualTo("ABERTA");
        assertThat(linhas(previaDoCsv)).containsExactlyInAnyOrder(
                "PROVAVEL " + notebook + " (" + notebook.substring(notebook.lastIndexOf(' ') + 1) + ")",
                "PROVAVEL ATACADO FICTICIO",
                "FORA PAGAMENTO RECEBIDO PAGAMENTO_DA_FATURA",
                "NOVA marcada LOJA DE MOVEIS FICTICIA PARCELA 1/4 (1/4)",
                "NOVA marcada POSTO ESTRELA FICTICIO [regra 3]",
                "NOVA marcada PET SHOP FICTICIO",
                "NOVA marcada LIVRARIA FICTICIA",
                "NOVA marcada MERCADO BOM PRECO [regra 1]",
                "NOVA marcada CINEMA FICTICIO",
                "NOVA marcada ESTORNO LIVRARIA FICTICIA",
                "NOVA marcada FARMACIA FICTICIA [regra 4]",
                "NOVA marcada IFOOD *PEDIDO [regra 5]",
                "NOVA marcada UBER *TRIP [regra 2]",
                "NOVA marcada SPOTIFY FICTICIO -> Spotify Fictício " + hoje);
        MvcTestResult importacaoDoCsv = confirmar(demo, pedido("cartaoId", sol, previaDoCsv), nomeDoCsv, bytesDoCsv);
        assertThat(importacaoDoCsv).hasStatus(201);
        JsonNode resultadoDoCsv = api.json(importacaoDoCsv);
        assertThat(resultadoDoCsv.get("importadas").asInt()).isEqualTo(11);
        assertThat(resultadoDoCsv.get("lancamentos").asInt()).isEqualTo(14);
        assertThat(resultadoDoCsv.get("parceladas").valueStream().map(p -> p.get("descricao").asString() + " "
                + p.get("parcelaInicial").asInt() + "/" + p.get("parcelas").asInt())).containsExactly("LOJA DE MOVEIS FICTICIA 1/4");
        assertThat(resultadoDoCsv.get("previstosConfirmados").valueStream().map(p -> p.get("descricao").asString()))
                .containsExactly("Spotify Fictício");
        assertThat(aConfirmar(demo)).doesNotContain("Spotify Fictício " + hoje);
    }

    @Test
    void oUsuarioComumEONomeDesconhecidoRecebem404() {
        UsuarioDeTeste comum = usuariosDeTeste.criar();
        assertThat(api.get(comum, "/api/demo/exemplos")).hasStatus(404);
        assertThat(api.get(comum, "/api/demo/exemplos/{nome}", "extrato-aurora-dezembro.ofx")).hasStatus(404);
        UsuarioDeTeste demo = criarDemo("10.7.0.2");
        assertThat(api.get(demo, "/api/demo/exemplos/{nome}", "extrato.ofx")).hasStatus(404)
                .bodyJson().extractingPath("detail").isEqualTo("Exemplo não encontrado.");
    }

    @Test
    void oDestinoRenomeadoVoltaNuloEOArquivoContinua() {
        UsuarioDeTeste demo = criarDemo("10.7.0.3");
        jdbc.update("UPDATE contas SET nome = 'Outro', nome_chave = 'outro' WHERE usuario_id = ? AND nome = 'Banco Aurora'", demo.id());
        JsonNode exemplos = api.json(api.get(demo, "/api/demo/exemplos"));
        assertThat(exemplos.get(0).get("contaId").isNull()).isTrue();
        assertThat(exemplos.get(1).get("cartaoId").isNull()).isFalse();
        assertThat(api.get(demo, "/api/demo/exemplos/{nome}", exemplos.get(0).get("nome").asString())).hasStatus(200);
    }

    private UsuarioDeTeste criarDemo(String ip) {
        MvcTestResult resposta = mvc.post().uri("/api/auth/demo").with(r -> {
            r.setRemoteAddr(ip);
            return r;
        }).contentType(MediaType.APPLICATION_JSON).content("{}").exchange();
        assertThat(resposta).hasStatus(200);
        JsonNode sessao = api.json(resposta);
        return new UsuarioDeTeste(sessao.get("usuario").get("id").asLong(), sessao.get("usuario").get("email").asString(), null,
                sessao.get("tokenAcesso").asString());
    }

    private long idPeloNome(UsuarioDeTeste usuario, String tabela, String nome) {
        return jdbc.queryForObject("SELECT id FROM " + tabela + " WHERE usuario_id = ? AND nome = ?", Long.class, usuario.id(), nome);
    }

    private static String resumo(JsonNode exemplo) {
        List<String> campos = new ArrayList<>();
        for (String campo : List.of("nome", "formato", "destino", "contaId", "cartaoId", "destinoNome", "fatura", "inicio", "fim",
                "linhas")) {
            campos.add(exemplo.get(campo).isNull() ? "null" : exemplo.get(campo).asString());
        }
        return String.join(" ", campos);
    }

    /** "NOVA marcada UBER *TRIP [regra 2]", "PROVAVEL NOTEBOOK FICTICIO PARCELA 7/10 (7/10)", "… -> Spotify Fictício 2026-12-03". */
    private static List<String> linhas(JsonNode previa) {
        List<String> linhas = new ArrayList<>();
        for (JsonNode linha : previa.get("linhas")) {
            StringBuilder texto = new StringBuilder(linha.get("situacao").asString());
            if (linha.get("marcada").asBoolean()) {
                texto.append(" marcada");
            }
            texto.append(' ').append(linha.get("descricao").asString());
            if (!linha.get("motivo").isNull()) {
                texto.append(' ').append(linha.get("motivo").asString());
            }
            if (!linha.get("parcela").isNull()) {
                texto.append(" (").append(linha.get("parcela").asInt()).append('/').append(linha.get("parcelas").asInt()).append(')');
            }
            if (!linha.get("sugestao").isNull()) {
                texto.append(" [regra ").append(linha.get("sugestao").get("posicao").asInt()).append(']');
            }
            JsonNode ligada = ligada(linha);
            if (ligada != null) {
                texto.append(" -> ").append(ligada.get("descricao").asString()).append(' ').append(ligada.get("data").asString())
                        .append(ligada.get("atrasada").asBoolean() ? " atrasada" : "");
            }
            linhas.add(texto.toString());
        }
        return linhas;
    }

    private static JsonNode ligada(JsonNode linha) {
        JsonNode ligacao = linha.get("ligacao");
        return ligacao.isNull() ? null : StreamSupport.stream(linha.get("candidatas").spliterator(), false)
                .filter(c -> c.get("recorrenciaId").asLong() == ligacao.get("recorrenciaId").asLong()
                        && c.get("periodo").asString().equals(ligacao.get("periodo").asString()))
                .findFirst().orElseThrow();
    }

    /** As marcadas, como a revisão confirma: a categoria da ocorrência ou da regra, a descrição delas e a ocorrência ligada. */
    private static String pedido(String lugar, long id, JsonNode previa) {
        List<String> escolhas = new ArrayList<>();
        for (JsonNode linha : previa.get("linhas")) {
            if (!linha.get("marcada").asBoolean()) {
                continue;
            }
            JsonNode ligada = ligada(linha);
            JsonNode sugestao = linha.get("sugestao");
            String categoria = ligada != null ? ligada.get("categoriaId").asString()
                    : sugestao.isNull() ? "null" : sugestao.get("categoriaId").asString();
            String descricao = ligada != null ? "\"" + ligada.get("descricao").asString() + "\""
                    : sugestao.isNull() || sugestao.get("descricao").isNull() ? "null" : "\"" + sugestao.get("descricao").asString() + "\"";
            String ocorrencia = ligada == null ? "null" : "{\"recorrenciaId\":" + ligada.get("recorrenciaId").asLong() + ",\"periodo\":\""
                    + ligada.get("periodo").asString() + "\"}";
            escolhas.add("{\"linha\":" + linha.get("linha").asInt() + ",\"categoriaId\":" + categoria + ",\"descricao\":" + descricao
                    + ",\"ocorrencia\":" + ocorrencia + "}");
        }
        String fatura = previa.get("fatura").isNull() ? "" : ",\"fatura\":\"" + previa.get("fatura").get("mes").asString() + "\"";
        return "{\"" + lugar + "\":" + id + fatura + ",\"hash\":\"" + previa.get("hash").asString() + "\",\"linhas\":["
                + String.join(",", escolhas) + "]}";
    }

    private MvcTestResult previa(UsuarioDeTeste usuario, String lugar, long id, String fatura, String nome, byte[] arquivo) {
        var pedido = mvc.post().uri("/api/importacoes/previa").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuario.tokenAcesso())
                .multipart().file(new MockMultipartFile("arquivo", nome, MediaType.APPLICATION_OCTET_STREAM_VALUE, arquivo))
                .param(lugar, String.valueOf(id));
        MvcTestResult resposta = fatura == null ? pedido.exchange() : pedido.param("fatura", fatura).exchange();
        assertThat(resposta).hasStatus(200);
        return resposta;
    }

    private MvcTestResult confirmar(UsuarioDeTeste usuario, String pedido, String nome, byte[] arquivo) {
        return mvc.post().uri("/api/importacoes").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuario.tokenAcesso())
                .multipart().file(new MockMultipartFile("arquivo", nome, MediaType.APPLICATION_OCTET_STREAM_VALUE, arquivo))
                .file(new MockMultipartFile("pedido", "", MediaType.APPLICATION_JSON_VALUE, pedido.getBytes(StandardCharsets.UTF_8)))
                .exchange();
    }

    /** "Conta de água Fictícia 2026-11-30 atrasada", na ordem da API. */
    private List<String> aConfirmar(UsuarioDeTeste usuario) {
        return api.json(api.get(usuario, "/api/recorrencias/a-confirmar")).get("ocorrencias").valueStream()
                .map(o -> o.get("descricao").asString() + " " + o.get("data").asString()
                        + (o.get("atrasada").asBoolean() ? " atrasada" : ""))
                .toList();
    }
}
