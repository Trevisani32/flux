package com.flux.importacao.interno;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class TravasDaLigacaoIT extends LigacaoBase {

    @Autowired
    private TransactionTemplate transacao;

    @Test
    void aConfirmacaoEsperaATravaDeRecorrenciasEConfereDeNovo() throws Exception {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        CompletableFuture<Void> pulada = segurarATravaE("recorrencias:", usuario.id(), 1,
                "insert into ocorrencias_tratadas (usuario_id, recorrencia_id, periodo, data_prevista, situacao) values (" + usuario.id()
                        + ", " + exemplo.internet() + ", '2026-11-01', '2026-11-26', 'PULADA')");
        MvcTestResult resultado = importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                escolha(1, null, "Internet Fictícia", exemplo.internet(), "2026-11-01"),
                escolha(2, null, "Diarista Fictícia", exemplo.diarista(), "2026-11-23")), "extrato-novembro.ofx", EXTRATO);
        pulada.get(15, TimeUnit.SECONDS);
        assertThat(resultado).hasStatus(201);
        JsonNode corpo = json(resultado);
        assertThat(corpo.get("importadas").asInt()).isEqualTo(2);
        assertThat(previstos(corpo)).containsExactly("Diarista Fictícia 2026-11-23 2026-11-27");
        assertThat(corpo.get("ligacoesPerdidas").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForList("select situacao from ocorrencias_tratadas where recorrencia_id = ? and periodo = '2026-11-01'",
                String.class, exemplo.internet())).containsExactly("PULADA");
    }

    @Test
    void encerrarNoMeioDoCaminhoTiraALigacao() throws Exception {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        CompletableFuture<Void> encerrada = segurarATravaE("recorrencias:", usuario.id(), 1,
                "update recorrencias set termina_em = '2026-11-25' where id = " + exemplo.diarista());
        MvcTestResult resultado = importar(usuario, pedido("contaId", exemplo.bancoHorizonte(), previa,
                escolha(1, null, "Internet Fictícia", exemplo.internet(), "2026-11-01"),
                escolha(2, null, "Diarista Fictícia", exemplo.diarista(), "2026-11-23")), "extrato-novembro.ofx", EXTRATO);
        encerrada.get(15, TimeUnit.SECONDS);
        assertThat(resultado).hasStatus(201);
        JsonNode corpo = json(resultado);
        assertThat(previstos(corpo)).containsExactly("Internet Fictícia 2026-11-01 2026-11-26");
        assertThat(corpo.get("ligacoesPerdidas").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from ocorrencias_tratadas where recorrencia_id = ?", Integer.class,
                exemplo.diarista())).isZero();
    }

    @Test
    void aImportacaoEAConfirmacaoAMaoNaoLigamAMesmaOcorrencia() throws Exception {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarARevisao(usuario).exemplo();
        JsonNode previa = json(previa(usuario, "contaId", exemplo.bancoHorizonte(), "extrato-novembro.ofx", EXTRATO));
        String pedido = pedido("contaId", exemplo.bancoHorizonte(), previa, escolha(1, null, "Internet Fictícia", exemplo.internet(),
                "2026-11-01"));
        CompletableFuture<Void> trava = segurarATravaE("contas:", usuario.id(), 2, "select 1");
        CompletableFuture<MvcTestResult> importacao = CompletableFuture.supplyAsync(
                () -> importar(usuario, pedido, "extrato-novembro.ofx", EXTRATO));
        CompletableFuture<MvcTestResult> aMao = CompletableFuture.supplyAsync(
                () -> confirmar(usuario, exemplo.internet(), "2026-11-01", "2026-11-26", "119.90"));
        trava.get(15, TimeUnit.SECONDS);
        MvcTestResult importada = importacao.get(15, TimeUnit.SECONDS);
        MvcTestResult confirmada = aMao.get(15, TimeUnit.SECONDS);
        assertThat(importada).hasStatus(201);
        int perdidas = json(importada).get("ligacoesPerdidas").asInt();
        if (confirmada.getResponse().getStatus() == 200) {
            assertThat(perdidas).isEqualTo(1);
        } else {
            assertThat(confirmada).hasStatus(422).bodyJson().extractingPath("detail").isEqualTo("Esta ocorrência já foi confirmada.");
            assertThat(perdidas).isZero();
        }
        assertThat(jdbc.queryForObject("select count(*) from ocorrencias_tratadas where recorrencia_id = ? and periodo = '2026-11-01'",
                Integer.class, exemplo.internet())).isEqualTo(1);
    }

    private CompletableFuture<Void> segurarATravaE(String chave, Long usuarioId, int esperando, String sql) throws InterruptedException {
        CountDownLatch travado = new CountDownLatch(1);
        CompletableFuture<Void> tarefa = CompletableFuture.runAsync(() -> transacao.executeWithoutResult(status -> {
            jdbc.queryForObject("select 1 from pg_advisory_xact_lock(hashtextextended(? || ?, 0))", Integer.class, chave,
                    String.valueOf(usuarioId));
            travado.countDown();
            Awaitility.await().atMost(Duration.ofSeconds(10)).pollInSameThread().pollInterval(Duration.ofMillis(20)).until(() -> {
                jdbc.execute("select pg_stat_clear_snapshot()");
                return jdbc.queryForObject("select count(*) from pg_stat_activity where pid <> pg_backend_pid() "
                        + "and datname = current_database() "
                        + "and wait_event_type = 'Lock' and wait_event = 'advisory'", Integer.class) >= esperando;
            });
            jdbc.execute(sql);
        }));
        assertThat(travado.await(10, TimeUnit.SECONDS)).isTrue();
        return tarefa;
    }
}
