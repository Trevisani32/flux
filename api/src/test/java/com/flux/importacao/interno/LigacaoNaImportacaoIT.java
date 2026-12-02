package com.flux.importacao.interno;

import java.util.List;
import java.util.stream.StreamSupport;

import com.flux.suporte.ApiDeTeste;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class LigacaoNaImportacaoIT extends LigacaoBase {

    private static final List<String> A_CONFIRMAR = List.of("Conta de água Fictícia 2026-11-20", "Plano do celular Fictício 2026-11-24",
            "Internet Fictícia 2026-11-26", "Diarista Fictícia 2026-11-27", "Academia Fictícia 2026-11-28", "Netflix Fictícia 2026-11-28",
            "Conta de luz Fictícia 2026-11-30", "Aluguel Fictício 2026-12-01", "Condomínio Fictício 2026-12-01",
            "Spotify Fictício 2026-12-02");

    @Test
    void aRevisaoSugereUmAUm() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Revisao revisao = montarARevisao(usuario);
        Exemplo exemplo = revisao.exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        assertThat(resumo(previa)).containsExactly(
                "7 NOVA desmarcada [Academia Fictícia 2026-11-28 -99.90] -> -",
                "1 NOVA marcada [Internet Fictícia 2026-11-26 -119.90, "
                        + "Plano do celular Fictício 2026-11-24 -115.00 atrasada] -> Internet Fictícia",
                "2 NOVA marcada [Diarista Fictícia 2026-11-27 -180.00] -> Diarista Fictícia",
                "3 NOVA marcada [Conta de água Fictícia 2026-11-20 -96.40 varia atrasada] -> Conta de água Fictícia",
                "4 NOVA marcada [] -> -",
                "5 NOVA marcada [] -> -",
                "6 PROVAVEL desmarcada [] -> -");
        long casa = idDaCategoria(usuario, "Contas da casa");
        JsonNode um = linha(previa, 1);
        assertThat(List.of(um.get("ligacao").get("recorrenciaId").asLong(), um.get("ligacao").get("periodo").asString()))
                .containsExactly(exemplo.internet(), "2026-11-01");
        assertThat(candidatasDaLinha(um)).containsExactly(
                exemplo.internet() + " 2026-11-01 2026-11-26 Internet Fictícia -119.90 false false " + casa,
                revisao.plano() + " 2026-11-01 2026-11-24 Plano do celular Fictício -115.00 false true " + casa);
        JsonNode dois = linha(previa, 2);
        assertThat(candidatasDaLinha(dois)).containsExactly(exemplo.diarista()
                + " 2026-11-23 2026-11-27 Diarista Fictícia -180.00 false false " + idDaCategoria(usuario, "Moradia"));
        assertThat(List.of(dois.get("sugestao").get("posicao").asInt(), linha(previa, 4).get("sugestao").get("posicao").asInt(),
                linha(previa, 5).get("sugestao").get("posicao").asInt())).containsExactly(2, 3, 1);
        assertThat(List.of(dois.get("sugestao").get("categoriaId").asLong(), linha(previa, 4).get("sugestao").get("categoriaId").asLong(),
                linha(previa, 5).get("sugestao").get("categoriaId").asLong())).containsExactly(idDaCategoria(usuario, "Outras despesas"),
                idDaCategoria(usuario, "Combustível"), idDaCategoria(usuario, "Delivery"));
        JsonNode parecido = linha(previa, 6).get("parecido");
        assertThat(List.of(parecido.get("descricao").asString(), parecido.get("data").asString(),
                parecido.get("manual").asBoolean(), parecido.get("excluido").asBoolean()))
                .containsExactly("Aluguel Fictício", "2026-11-01", true, false);
        JsonNode recorrencia = parecido.get("recorrencia");
        assertThat(List.of(recorrencia.get("recorrenciaId").asLong(), recorrencia.get("descricao").asString(),
                recorrencia.get("frequencia").asString(), recorrencia.get("periodo").asString()))
                .containsExactly(exemplo.aluguel(), "Aluguel Fictício", "MENSAL", "2026-11-01");
        assertThat(linha(previa, 7).get("futuro").asBoolean()).isTrue();
    }

    private JsonNode importarAsCinco(UsuarioDeTeste usuario, Exemplo exemplo) {
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        long casa = idDaCategoria(usuario, "Contas da casa");
        MvcTestResult resultado = importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                escolha(1, casa, "Internet Fictícia", exemplo.internet(), "2026-11-01"),
                escolha(2, idDaCategoria(usuario, "Moradia"), "Diarista Fictícia", exemplo.diarista(), "2026-11-23"),
                escolha(3, casa, "Conta de água Fictícia", exemplo.agua(), "2026-11-01"),
                escolha(4, idDaCategoria(usuario, "Combustível"), null, null, null),
                escolha(5, idDaCategoria(usuario, "Delivery"), null, null, null)), "extrato-novembro.ofx", EXTRATO);
        assertThat(resultado).hasStatus(201);
        return json(resultado);
    }

    @Test
    void aConfirmacaoConfirmaOsPrevistosPelaImportacao() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        assertThat(aConfirmarDe(usuario)).containsExactlyElementsOf(A_CONFIRMAR);
        JsonNode corpo = importarAsCinco(usuario, exemplo);
        assertThat(List.of(corpo.get("importadas").asInt(), corpo.get("desmarcadas").asInt(), corpo.get("jaImportadas").asInt(),
                corpo.get("deFora").asInt(), corpo.get("entraramPorOutra").asInt(), corpo.get("ligacoesPerdidas").asInt()))
                .containsExactly(5, 2, 0, 0, 0, 0);
        assertThat(corpo.get("saldoDeHoje").decimalValue()).isEqualByComparingTo("-1606.60");
        assertThat(previstos(corpo)).containsExactly("Internet Fictícia 2026-11-01 2026-11-26", "Diarista Fictícia 2026-11-23 2026-11-27",
                "Conta de água Fictícia 2026-11-01 2026-11-20");
        long importacao = corpo.get("importacaoId").asLong();
        assertThat(jdbc.queryForList("select l.data || ' ' || l.descricao || ' | ' || l.descricao_banco || ' | ' || l.valor || ' | ' "
                + "|| c.nome from lancamentos l join categorias c on c.id = l.categoria_id where l.importacao_id = ? order by l.data desc",
                String.class, importacao)).containsExactly("2026-11-25 Internet Fictícia | DEB AUT NETFIBRA 26 | -119.90 | Contas da casa",
                "2026-11-24 Diarista Fictícia | PIX ENVIADO MARIA FICT | -180.00 | Moradia",
                "2026-11-23 Conta de água Fictícia | DEB AUT SABESP FICT | -102.15 | Contas da casa",
                "2026-11-22 POSTO FICT 123 | POSTO FICT 123 | -210.00 | Combustível",
                "2026-11-21 IFOOD *FICT | IFOOD *FICT | -34.90 | Delivery");
        assertThat(jdbc.queryForList("select r.descricao || ' ' || t.periodo || ' ' || t.data_prevista || ' ' || t.situacao || ' ' "
                + "|| l.descricao_banco from ocorrencias_tratadas t join recorrencias r on r.id = t.recorrencia_id join lancamentos l "
                + "on l.id = t.lancamento_id where l.importacao_id = ? order by t.data_prevista", String.class, importacao))
                .containsExactly("Conta de água Fictícia 2026-11-01 2026-11-20 EFETIVADA DEB AUT SABESP FICT",
                        "Internet Fictícia 2026-11-01 2026-11-26 EFETIVADA DEB AUT NETFIBRA 26",
                        "Diarista Fictícia 2026-11-23 2026-11-27 EFETIVADA PIX ENVIADO MARIA FICT");
        assertThat(aConfirmarDe(usuario)).containsExactly("Plano do celular Fictício 2026-11-24", "Academia Fictícia 2026-11-28",
                "Netflix Fictícia 2026-11-28", "Conta de luz Fictícia 2026-11-30", "Aluguel Fictício 2026-12-01",
                "Condomínio Fictício 2026-12-01", "Spotify Fictício 2026-12-02");
        long daInternet = jdbc.queryForObject("select id from lancamentos where importacao_id = ? and data = '2026-11-25'", Long.class,
                importacao);
        assertThat(StreamSupport.stream(historico(usuario, exemplo.internet()).get("itens").spliterator(), false)
                .map(item -> item.get("situacao").asString() + " " + item.get("periodo").asString() + " "
                        + item.get("dataPrevista").asString()
                        + " " + (item.get("data").isNull() ? "-" : item.get("data").asString()) + " "
                        + (item.get("lancamentoId").isNull() ? "-" : item.get("lancamentoId").asLong()))
                .toList()).containsExactly("PREVISTA 2026-12-01 2026-12-26 - -",
                        "EFETIVADA 2026-11-01 2026-11-26 2026-11-25 " + daInternet);
    }

    @Test
    void desfazerAImportacaoDevolveAsOcorrencias() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode corpo = importarAsCinco(usuario, exemplo);
        assertThat(api.acao(usuario, "/api/importacoes/{id}/desfazer", corpo.get("importacaoId").asLong())).hasStatus(200);
        assertThat(aConfirmarDe(usuario)).containsExactlyElementsOf(A_CONFIRMAR);
        assertThat(jdbc.queryForList("select r.descricao || ' ' || t.situacao from ocorrencias_tratadas t join recorrencias r "
                + "on r.id = t.recorrencia_id where t.usuario_id = ? order by r.descricao", String.class, usuario.id()))
                .containsExactly("Academia Fictícia PULADA", "Aluguel Fictício EFETIVADA", "Curso de inglês Fictício EFETIVADA");
    }

    @Test
    void aLigacaoQueNaoServeMaisNaoEGravada() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        assertThat(pular(usuario, exemplo.internet(), "2026-11-01")).hasStatus(200);
        MvcTestResult resultado = importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                escolha(1, null, "Internet Fictícia", exemplo.internet(), "2026-11-01"),
                escolha(2, null, "Diarista Fictícia", exemplo.diarista(), "2026-11-23"),
                escolha(3, null, null, exemplo.plano(), "2026-12-01"),
                escolha(4, null, null, exemplo.agua(), "2026-11-01"),
                escolha(5, null, null, exemplo.diarista(), "2026-11-23")), "extrato-novembro.ofx", EXTRATO);
        assertThat(resultado).hasStatus(201);
        JsonNode corpo = json(resultado);
        assertThat(corpo.get("importadas").asInt()).isEqualTo(5);
        assertThat(previstos(corpo)).containsExactly("Diarista Fictícia 2026-11-23 2026-11-27");
        assertThat(corpo.get("ligacoesPerdidas").asInt()).isEqualTo(4);
        assertThat(jdbc.queryForList("select descricao from lancamentos where importacao_id = ? order by data desc", String.class,
                corpo.get("importacaoId").asLong())).containsExactly("Internet Fictícia", "Diarista Fictícia", "DEB AUT SABESP FICT",
                "POSTO FICT 123", "IFOOD *FICT");
        assertThat(aConfirmarDe(usuario)).containsExactly("Conta de água Fictícia 2026-11-20", "Plano do celular Fictício 2026-11-24",
                "Academia Fictícia 2026-11-28", "Netflix Fictícia 2026-11-28", "Conta de luz Fictícia 2026-11-30",
                "Aluguel Fictício 2026-12-01", "Condomínio Fictício 2026-12-01", "Spotify Fictício 2026-12-02");
    }

    @Test
    void aLigacaoRepetidaNoPedidoFicaComAPrimeira() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        byte[] extrato = ImportacaoBase.ofx("0260", "70707-4",
                ImportacaoBase.transacao("d1", "2026-11-24", "-180.00", "PIX ENVIADO MARIA FICT"),
                ImportacaoBase.transacao("d2", "2026-11-25", "-180.00", "PIX ENVIADO MARIA 2"));
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "diarista.ofx", extrato));
        assertThat(resumo(previa)).containsExactly("2 NOVA marcada [Diarista Fictícia 2026-11-27 -180.00] -> Diarista Fictícia",
                "1 NOVA marcada [Diarista Fictícia 2026-11-27 -180.00] -> -");
        MvcTestResult resultado = importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                escolha(1, null, "Diarista Fictícia", exemplo.diarista(), "2026-11-23"),
                escolha(2, null, "Diarista Fictícia", exemplo.diarista(), "2026-11-23")), "diarista.ofx", extrato);
        assertThat(resultado).hasStatus(201);
        JsonNode corpo = json(resultado);
        assertThat(corpo.get("importadas").asInt()).isEqualTo(2);
        assertThat(previstos(corpo)).containsExactly("Diarista Fictícia 2026-11-23 2026-11-27");
        assertThat(corpo.get("ligacoesPerdidas").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForList("select l.data || ' ' || t.situacao from ocorrencias_tratadas t "
                + "join lancamentos l on l.id = t.lancamento_id "
                + "where t.recorrencia_id = ?", String.class, exemplo.diarista())).containsExactly("2026-11-24 EFETIVADA");
    }

    @Test
    void aOcorrenciaIncompletaE400() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        ApiDeTeste.assertCampo(importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                "{\"linha\":1,\"categoriaId\":null,\"descricao\":null,\"ocorrencia\":{\"recorrenciaId\":null,\"periodo\":\"2026-11-01\"}}"),
                "extrato-novembro.ofx", EXTRATO), "linhas[0].ocorrencia.recorrenciaId", "Informe a recorrência.");
        ApiDeTeste.assertCampo(importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                "{\"linha\":1,\"categoriaId\":null,\"descricao\":null,\"ocorrencia\":{\"recorrenciaId\":" + exemplo.internet()
                        + ",\"periodo\":null}}"), "extrato-novembro.ofx", EXTRATO), "linhas[0].ocorrencia.periodo", "Informe o período.");
        assertThat(jdbc.queryForObject("select count(*) from importacoes where usuario_id = ?", Integer.class, usuario.id())).isZero();
    }
}
