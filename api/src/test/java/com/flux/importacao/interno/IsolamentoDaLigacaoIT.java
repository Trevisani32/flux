package com.flux.importacao.interno;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static com.flux.suporte.ApiDeTeste.conta;
import static org.assertj.core.api.Assertions.assertThat;

class IsolamentoDaLigacaoIT extends LigacaoBase {

    @Test
    void oUsuarioBNaoVeNemLigaAOcorrenciaDeA() {
        fixarHojeEm20261125();
        UsuarioDeTeste a = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(a);
        UsuarioDeTeste b = usuariosDeTeste.criar();
        long contaB = api.idCriado(api.post(b, "/api/contas", conta("Conta B", "CORRENTE", "100", "2026-11-01", "null")));
        byte[] extrato = ImportacaoBase.ofx("0260", "70707-2",
                ImportacaoBase.transacao("b1", "2026-11-25", "-119.90", "DEB AUT NETFIBRA 26"));
        JsonNode previa = json(previa(b, "contaId", contaB, "b.ofx", extrato));
        assertThat(resumo(previa)).containsExactly("1 NOVA marcada [] -> -");
        MvcTestResult importada = importar(b, pedido("contaId", contaB, previa, escolha(1, null, null, exemplo.internet(), "2026-11-01")),
                "b.ofx", extrato);
        assertThat(importada).hasStatus(201);
        JsonNode corpo = json(importada);
        assertThat(previstos(corpo)).isEmpty();
        assertThat(corpo.get("ligacoesPerdidas").asInt()).isEqualTo(1);
        assertThat(aConfirmarDe(a)).containsExactly("Conta de água Fictícia 2026-11-20", "Internet Fictícia 2026-11-26",
                "Diarista Fictícia 2026-11-27", "Academia Fictícia 2026-11-28", "Netflix Fictícia 2026-11-28",
                "Conta de luz Fictícia 2026-11-30", "Aluguel Fictício 2026-12-01", "Condomínio Fictício 2026-12-01",
                "Spotify Fictício 2026-12-02");
        assertThat(jdbc.queryForList("select r.descricao || ' ' || t.situacao from ocorrencias_tratadas t join recorrencias r "
                + "on r.id = t.recorrencia_id where t.usuario_id = ? order by r.descricao", String.class, a.id()))
                .containsExactly("Academia Fictícia PULADA", "Curso de inglês Fictício EFETIVADA");
        assertThat(jdbc.queryForObject("select count(*) from ocorrencias_tratadas where usuario_id = ?", Integer.class, b.id())).isZero();
    }
}
