package com.flux.importacao.interno;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class LigacaoNaFaturaIT extends LigacaoBase {

    static final byte[] FATURA = ("OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\n\n"
            + "<OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><CURDEF>BRL\n"
            + "<CCACCTFROM><ACCTID>0000</CCACCTFROM>\n<BANKTRANLIST>\n"
            + "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261125<TRNAMT>-55.90<MEMO>STREAMING FICT Parcela 1/2</STMTTRN>\n"
            + "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261125<TRNAMT>-55.90<MEMO>NETFLIX.COM FICT</STMTTRN>\n"
            + "<STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261125<TRNAMT>55.90<MEMO>ESTORNO NETFLIX FICT</STMTTRN>\n"
            + "</BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>\n").getBytes(StandardCharsets.UTF_8);

    private static final List<String> ANTES = List.of("Conta de água Fictícia 2026-11-20", "Internet Fictícia 2026-11-26",
            "Diarista Fictícia 2026-11-27", "Academia Fictícia 2026-11-28", "Netflix Fictícia 2026-11-28",
            "Conta de luz Fictícia 2026-11-30",
            "Aluguel Fictício 2026-12-01", "Condomínio Fictício 2026-12-01", "Spotify Fictício 2026-12-02");

    private JsonNode importarAFatura(UsuarioDeTeste usuario, Exemplo exemplo) {
        assertThat(aConfirmarDe(usuario)).containsExactlyElementsOf(ANTES);
        JsonNode previa = json(previa(usuario, "cartaoId", exemplo.cartaoLua(), "fatura-lua.ofx", FATURA));
        JsonNode fatura = previa.get("fatura");
        assertThat(List.of(fatura.get("mes").asString(), fatura.get("fechamento").asString(),
                fatura.get("vencimento").asString(), fatura.get("situacao").asString()))
                .containsExactly("2026-12", "2026-11-25", "2026-12-05", "ABERTA");
        assertThat(resumo(previa)).containsExactly("3 NOVA marcada [] -> -",
                "2 NOVA marcada [Netflix Fictícia 2026-11-28 -55.90] -> Netflix Fictícia", "1 NOVA marcada [] -> -");
        MvcTestResult resultado = importar(usuario, pedido("cartaoId", exemplo.cartaoLua(), previa,
                escolha(1, null, null, exemplo.netflix(), "2026-11-01"),
                escolha(2, null, "Netflix Fictícia", exemplo.netflix(), "2026-11-01"),
                escolha(3, null, null, null, null)), "fatura-lua.ofx", FATURA);
        assertThat(resultado).hasStatus(201);
        return json(resultado);
    }

    @Test
    void aCompraAVistaLigaAPrevistaDoCartao() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        JsonNode corpo = importarAFatura(usuario, exemplo);
        assertThat(List.of(corpo.get("importadas").asInt(), corpo.get("lancamentos").asInt(), corpo.get("ligacoesPerdidas").asInt()))
                .containsExactly(3, 4, 1);
        assertThat(previstos(corpo)).containsExactly("Netflix Fictícia 2026-11-01 2026-11-28");
        assertThat(jdbc.queryForList("select t.situacao || ' ' || (t.lancamento_id is null) || ' ' || c.parcelas || ' ' || c.valor_total "
                + "|| ' ' || l.descricao || ' | ' || l.descricao_banco from ocorrencias_tratadas t join compras c on c.id = t.compra_id "
                + "join lancamentos l on l.compra_id = c.id where t.recorrencia_id = ?", String.class, exemplo.netflix()))
                .containsExactly("EFETIVADA true 1 55.90 Netflix Fictícia | NETFLIX.COM FICT");
        assertThat(aConfirmarDe(usuario)).containsExactlyElementsOf(ANTES.stream()
                .filter(item -> !item.startsWith("Netflix")).toList());
    }

    @Test
    void aCompraConfirmadaAMaoNoCartaoViraProvavelDuplicada() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        assertThat(confirmar(usuario, exemplo.netflix(), "2026-11-01", "2026-11-24", "55.90")).hasStatus(200);
        byte[] fatura = ("OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\n\n<OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><CURDEF>BRL\n"
                + "<CCACCTFROM><ACCTID>0000</CCACCTFROM>\n<BANKTRANLIST>\n"
                + "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261125<TRNAMT>-55.90<MEMO>NETFLIX.COM FICT</STMTTRN>\n"
                + "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261125<TRNAMT>-23.00<MEMO>PADARIA FICT</STMTTRN>\n"
                + "</BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>\n").getBytes(StandardCharsets.UTF_8);
        JsonNode previa = json(previa(usuario, "cartaoId", exemplo.cartaoLua(), "fatura-netflix.ofx", fatura));
        assertThat(resumo(previa)).containsExactly("2 NOVA marcada [] -> -", "1 PROVAVEL desmarcada [] -> -");
        JsonNode parecido = linha(previa, 1).get("parecido");
        JsonNode recorrencia = parecido.get("recorrencia");
        assertThat(List.of(parecido.get("descricao").asString(), parecido.get("data").asString(),
                parecido.get("manual").asBoolean(), recorrencia.get("recorrenciaId").asLong(),
                recorrencia.get("descricao").asString(), recorrencia.get("frequencia").asString(),
                recorrencia.get("periodo").asString()))
                .containsExactly("Netflix Fictícia", "2026-11-24", true, exemplo.netflix(), "Netflix Fictícia", "MENSAL",
                        "2026-11-01");
    }

    @Test
    void desfazerAImportacaoDaFaturaDevolveAOcorrencia() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        JsonNode corpo = importarAFatura(usuario, exemplo);
        assertThat(api.acao(usuario, "/api/importacoes/{id}/desfazer", corpo.get("importacaoId").asLong())).hasStatus(200);
        assertThat(aConfirmarDe(usuario)).containsExactlyElementsOf(ANTES);
        assertThat(jdbc.queryForObject("select count(*) from ocorrencias_tratadas where recorrencia_id = ?", Integer.class,
                exemplo.netflix())).isZero();
    }
}
