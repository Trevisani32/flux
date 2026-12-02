package com.flux.importacao.interno;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class ConfirmadaAMaoIT extends LigacaoBase {

    @Test
    void aRegraDeSempreVemAntesECadaLancamentoCasaComUmaLinha() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        byte[] extrato = ImportacaoBase.ofx("0260", "70707-1",
                ImportacaoBase.transacao("a1", "2026-11-03", "-1850.00", "TED ALUGUEL IMOB FICT"),
                ImportacaoBase.transacao("a2", "2026-11-01", "-1850.00", "TED ALUGUEL"),
                ImportacaoBase.transacao("a3", "2026-11-04", "-1850.00", "TED ALUGUEL 2"));
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "aluguel.ofx", extrato));
        assertThat(resumo(previa)).containsExactly("3 NOVA marcada [] -> -", "1 NOVA marcada [] -> -", "2 PROVAVEL desmarcada [] -> -");
        JsonNode recorrencia = linha(previa, 2).get("parecido").get("recorrencia");
        assertThat(recorrencia.get("recorrenciaId").asLong() + " " + recorrencia.get("descricao").asString() + " "
                + recorrencia.get("frequencia").asString() + " " + recorrencia.get("periodo").asString())
                .isEqualTo(exemplo.aluguel() + " Aluguel Fictício MENSAL 2026-11-01");
    }

    @Test
    void oImportadoLigadoNaoEConfirmacaoAMao() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        long importado = importado(usuario, exemplo.bancoHorizonte(), "2026-11-24", "-201.37", "ENEL DEB AUT FICT");
        assertThat(ligar(usuario, exemplo.luz(), "2026-11-01", importado, null)).hasStatus(200);
        byte[] extrato = ImportacaoBase.ofx("0260", "70707-3", ImportacaoBase.transacao("e1", "2026-11-25", "-201.37", "ENEL FICT"));
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "enel.ofx", extrato));
        assertThat(resumo(previa)).containsExactly("1 NOVA marcada [] -> -");
    }
}
