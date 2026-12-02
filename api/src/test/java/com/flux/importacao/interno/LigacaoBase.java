package com.flux.importacao.interno;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import com.flux.recorrencias.interno.RecorrenciasBase;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Apoio das ligações da importação (Fatia 07c): o exemplo da 07a, o da revisão e os pedidos multipart. */
abstract class LigacaoBase extends RecorrenciasBase {

    static final byte[] EXTRATO = ImportacaoBase.ofx("0260", "70707-0",
            ImportacaoBase.transacao("l1", "2026-11-25", "-119.90", "DEB AUT NETFIBRA 26"),
            ImportacaoBase.transacao("l2", "2026-11-24", "-180.00", "PIX ENVIADO MARIA FICT"),
            ImportacaoBase.transacao("l3", "2026-11-23", "-102.15", "DEB AUT SABESP FICT"),
            ImportacaoBase.transacao("l4", "2026-11-22", "-210.00", "POSTO FICT 123"),
            ImportacaoBase.transacao("l5", "2026-11-21", "-34.90", "IFOOD *FICT"),
            ImportacaoBase.transacao("l6", "2026-11-03", "-1850.00", "TED ALUGUEL IMOB FICT"),
            ImportacaoBase.transacao("l7", "2026-11-26", "-99.90", "ACADEMIA FICT"));

    record Revisao(Exemplo exemplo, long plano, long manualDoAluguel) {
    }

    Revisao montarARevisao(UsuarioDeTeste usuario) {
        Exemplo exemplo = montarOExemplo(usuario);
        long plano = api.idCriado(api.post(usuario, "/api/recorrencias", recorrencia("DESPESA", "Plano do celular Fictício", "115.00",
                false, idDaCategoria(usuario, "Contas da casa"), exemplo.bancoHorizonte(), null, "MENSAL", 24, "2026-11-01", null)));
        jdbc.update("update recorrencias set ocorrencias_desde = '2026-11-01' where id = ?", plano);
        jdbc.update("update recorrencias set comeca_em = '2026-11-01', ocorrencias_desde = '2026-11-01' where id = ?", exemplo.aluguel());
        long manual = json(confirmar(usuario, exemplo.aluguel(), "2026-11-01", "2026-11-01", "1850.00")).get("lancamentoId").asLong();
        assertThat(api.post(usuario, "/api/regras", regra("posto", idDaCategoria(usuario, "Combustível")))).hasStatus(201);
        assertThat(api.post(usuario, "/api/regras", regra("pix enviado", idDaCategoria(usuario, "Outras despesas")))).hasStatus(201);
        assertThat(api.post(usuario, "/api/regras", regra("ifood", idDaCategoria(usuario, "Delivery")))).hasStatus(201);
        return new Revisao(exemplo, plano, manual);
    }

    static String regra(String texto, long categoriaId) {
        return "{\"condicao\":\"CONTEM\",\"texto\":\"" + texto + "\",\"contaId\":null,\"categoriaId\":" + categoriaId
                + ",\"descricao\":null}";
    }

    MvcTestResult previa(UsuarioDeTeste usuario, String lugar, long id, String nome, byte[] arquivo) {
        return mvc.post().uri("/api/importacoes/previa").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuario.tokenAcesso())
                .multipart().file(new MockMultipartFile("arquivo", nome, MediaType.APPLICATION_OCTET_STREAM_VALUE, arquivo))
                .param(lugar, String.valueOf(id)).exchange();
    }

    MvcTestResult importar(UsuarioDeTeste usuario, String pedido, String nome, byte[] arquivo) {
        return mvc.post().uri("/api/importacoes").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuario.tokenAcesso())
                .multipart().file(new MockMultipartFile("arquivo", nome, MediaType.APPLICATION_OCTET_STREAM_VALUE, arquivo))
                .file(new MockMultipartFile("pedido", "", MediaType.APPLICATION_JSON_VALUE, pedido.getBytes(StandardCharsets.UTF_8)))
                .exchange();
    }

    static String pedido(String lugar, long id, JsonNode previa, String... escolhas) {
        String fatura = previa.get("fatura").isNull() ? "" : ",\"fatura\":\"" + previa.get("fatura").get("mes").asString() + "\"";
        return "{\"" + lugar + "\":" + id + fatura + ",\"hash\":\"" + previa.get("hash").asString() + "\",\"linhas\":["
                + String.join(",", escolhas) + "]}";
    }

    static String escolha(int linha, Long categoriaId, String descricao, Long recorrenciaId, String periodo) {
        String ocorrencia = recorrenciaId == null ? "null" : "{\"recorrenciaId\":" + recorrenciaId + ",\"periodo\":\"" + periodo + "\"}";
        return "{\"linha\":" + linha + ",\"categoriaId\":" + categoriaId + ",\"descricao\":"
                + (descricao == null ? "null" : "\"" + descricao + "\"") + ",\"ocorrencia\":" + ocorrencia + "}";
    }

    /** "1 NOVA marcada [Internet Fictícia 2026-11-26 -119.90, …] -> Internet Fictícia", na ordem da API. */
    static List<String> resumo(JsonNode previa) {
        List<String> linhas = new ArrayList<>();
        for (JsonNode linha : previa.get("linhas")) {
            List<String> candidatas = new ArrayList<>();
            String sugerida = "-";
            for (JsonNode candidata : linha.get("candidatas")) {
                candidatas.add(candidata.get("descricao").asString() + " " + candidata.get("data").asString() + " "
                        + candidata.get("valor").decimalValue().setScale(2, RoundingMode.UNNECESSARY).toPlainString()
                        + (candidata.get("valorVaria").asBoolean() ? " varia" : "")
                        + (candidata.get("atrasada").asBoolean() ? " atrasada" : ""));
                JsonNode ligacao = linha.get("ligacao");
                if (!ligacao.isNull() && ligacao.get("recorrenciaId").asLong() == candidata.get("recorrenciaId").asLong()
                        && ligacao.get("periodo").asString().equals(candidata.get("periodo").asString())) {
                    sugerida = candidata.get("descricao").asString();
                }
            }
            linhas.add(linha.get("linha").asInt() + " " + linha.get("situacao").asString() + " "
                    + (linha.get("marcada").asBoolean() ? "marcada" : "desmarcada") + " " + candidatas + " -> " + sugerida);
        }
        return linhas;
    }

    static JsonNode linha(JsonNode previa, int numero) {
        return StreamSupport.stream(previa.get("linhas").spliterator(), false).filter(linha -> linha.get("linha").asInt() == numero)
                .findFirst().orElseThrow();
    }

    /** As candidatas completas de uma linha: id, período, data, descrição, valor, varia, atrasada e categoria. */
    static List<String> candidatasDaLinha(JsonNode linha) {
        return StreamSupport.stream(linha.get("candidatas").spliterator(), false)
                .map(candidata -> candidata.get("recorrenciaId").asLong() + " " + candidata.get("periodo").asString() + " "
                        + candidata.get("data").asString() + " " + candidata.get("descricao").asString() + " "
                        + candidata.get("valor").decimalValue().setScale(2, RoundingMode.UNNECESSARY).toPlainString() + " "
                        + candidata.get("valorVaria").asBoolean() + " " + candidata.get("atrasada").asBoolean() + " "
                        + (candidata.get("categoriaId").isNull() ? "-" : candidata.get("categoriaId").asLong()))
                .toList();
    }

    /** As ocorrências do "A confirmar": "Internet Fictícia 2026-11-26". */
    List<String> aConfirmarDe(UsuarioDeTeste usuario) {
        return StreamSupport.stream(aConfirmar(usuario).get("ocorrencias").spliterator(), false)
                .map(item -> item.get("descricao").asString() + " " + item.get("data").asString()).collect(Collectors.toList());
    }

    /** Os previstos do resultado: "Internet Fictícia 2026-11-01 2026-11-26". */
    static List<String> previstos(JsonNode resultado) {
        return StreamSupport.stream(resultado.get("previstosConfirmados").spliterator(), false)
                .map(item -> item.get("descricao").asString() + " " + item.get("periodo").asString() + " " + item.get("data").asString())
                .toList();
    }
}
