package com.flux.demo.interno;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReferenceArray;

import com.flux.suporte.IntegracaoBase;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** Limite, teto, sessão, limpeza, bloqueios, e-mail e exportação da demonstração. */
class DemoIT extends IntegracaoBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DemoService demoService;

    @Autowired
    private PropriedadesDemo propriedades;

    @AfterEach
    void apagarAsDemonstracoes() {
        jdbc.update("DELETE FROM usuarios WHERE demo_expira_em IS NOT NULL");
    }

    @Test
    void oLimitePorIpEDeTresPorHoraComRetryAfter() {
        // Um formulário de outro site não cria demo nem gasta o limite: só JSON.
        assertThat(mvc.post().uri("/api/auth/demo").with(r -> { r.setRemoteAddr("10.9.0.1"); return r; })
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("a=1").exchange()).hasStatus(415);
        assertThat(mvc.post().uri("/api/auth/demo").with(r -> { r.setRemoteAddr("10.9.0.1"); return r; })
                .contentType(MediaType.TEXT_PLAIN).content("{}").exchange()).hasStatus(415);
        assertThat(mvc.post().uri("/api/auth/demo").with(r -> { r.setRemoteAddr("10.9.0.1"); return r; }).exchange())
                .hasStatus(415);
        assertThat(ativas()).isZero();
        for (int i = 0; i < 3; i++) {
            assertThat(criar("10.9.0.1")).hasStatus(200);
        }
        MvcTestResult quarta = criar("10.9.0.1");
        assertThat(quarta).hasStatus(429).bodyJson().extractingPath("title").isEqualTo("Muitas tentativas");
        assertThat(quarta.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(criar("10.9.0.2")).hasStatus(200);
    }

    @Test
    void noTetoSoUmaDeCincoAoMesmoTempoEntraEOsRecusadosNaoGastamOLimite() throws InterruptedException {
        encherAte(propriedades.teto() - 1);
        CountDownLatch largada = new CountDownLatch(1);
        AtomicReferenceArray<MvcTestResult> respostas = new AtomicReferenceArray<>(5);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            int n = i;
            threads.add(Thread.ofVirtual().start(() -> {
                try {
                    largada.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                respostas.set(n, criar("10.9.1." + n));
            }));
        }
        largada.countDown();
        for (Thread thread : threads) {
            thread.join();
        }
        List<Integer> status = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            status.add(respostas.get(i).getResponse().getStatus());
            if (respostas.get(i).getResponse().getStatus() == 503) {
                assertThat(respostas.get(i)).bodyJson().extractingPath("title").isEqualTo("Demonstração cheia");
                assertThat(respostas.get(i).getResponse().getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("900");
            }
        }
        assertThat(status).containsExactlyInAnyOrder(200, 503, 503, 503, 503);
        assertThat(ativas()).isEqualTo(propriedades.teto());

        for (int i = 0; i < 4; i++) {
            assertThat(criar("10.9.2.1")).hasStatus(503);
        }
        jdbc.update("DELETE FROM usuarios WHERE id = (SELECT max(id) FROM usuarios WHERE demo_expira_em IS NOT NULL)");
        assertThat(criar("10.9.2.1")).hasStatus(200);
    }

    @Test
    void aSessaoNaoPassaDoFimDaDemonstracao() {
        MvcTestResult resposta = criar("10.9.3.1");
        assertThat(resposta).hasStatus(200);
        String cookie = resposta.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("flux_renovacao=").contains("HttpOnly").contains("SameSite=Strict").contains("Path=/api/auth");
        assertThat(maxAge(cookie)).isBetween(86_390L, 86_400L);
        JsonNode sessao = api.json(resposta);
        Instant expira = Instant.parse(sessao.get("usuario").get("demo").get("expiraEm").asString());
        assertThat(Instant.parse(sessao.get("expiraEm").asString())).isBefore(expira);

        relogioDeTeste.avancar(Duration.ofHours(23).plusMinutes(55));
        MvcTestResult renovada = renovar(valor(cookie));
        assertThat(renovada).hasStatus(200);
        assertThat(Instant.parse(api.json(renovada).get("expiraEm").asString())).isEqualTo(expira.truncatedTo(ChronoUnit.SECONDS));
        String cookieNovo = renovada.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(maxAge(cookieNovo)).isBetween(290L, 300L);

        relogioDeTeste.avancar(Duration.ofMinutes(5).plusSeconds(1));
        assertThat(renovar(valor(cookieNovo))).hasStatus(401);
    }

    @Test
    void aLimpezaApagaSoAsDemonstracoesVencidasEmCascata() {
        long demo = api.json(criar("10.9.4.1")).get("usuario").get("id").asLong();
        UsuarioDeTeste comum = usuariosDeTeste.criar();
        assertThat(api.post(comum, "/api/contas", com.flux.suporte.ApiDeTeste.conta("Conta", "CORRENTE", "10", "2026-01-01", "null")))
                .hasStatus(201);

        assertThat(demoService.apagarVencidas()).isZero();
        relogioDeTeste.avancar(propriedades.duracao().plusSeconds(1));
        assertThat(demoService.apagarVencidas()).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE id = ?", Long.class, demo)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos WHERE usuario_id = ?", Long.class, demo)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE id = ?", Long.class, comum.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM contas WHERE usuario_id = ?", Long.class, comum.id())).isEqualTo(1);
    }

    @Test
    void aDemonstracaoNaoTrocaEmailNemSenhaNemExcluiAConta() {
        UsuarioDeTeste demo = demo(criar("10.9.5.1"));
        assertThat(api.post(demo, "/api/usuarios/me/email", "{\"novoEmail\":\"novo@teste.local\",\"senhaAtual\":\"qualquer\"}"))
                .hasStatus(422).bodyJson().extractingPath("detail").isEqualTo("Na demonstração não dá para trocar o e-mail.");
        assertThat(api.put(demo, "/api/usuarios/me/senha", "{\"senhaAtual\":\"qualquer\",\"novaSenha\":\"uma-senha-nova-1\"}"))
                .hasStatus(422).bodyJson().extractingPath("detail").isEqualTo("Na demonstração não dá para trocar a senha.");
        assertThat(mvc.delete().uri("/api/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + demo.tokenAcesso())
                .contentType(MediaType.APPLICATION_JSON).content("{\"senhaAtual\":\"qualquer\"}").exchange())
                .hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Na demonstração não dá para excluir a conta. Use “Encerrar a demonstração”.");
        assertThat(api.json(api.get(demo, "/api/usuarios/me")).get("demo").get("expiraEm").asString()).isNotBlank();
    }

    @Test
    void nenhumEmailVaiParaAsDemonstracoes() {
        UsuarioDeTeste demo = demo(criar("10.9.6.1"));
        assertThat(demo.email()).matches("demo-[0-9a-f]{16}@demo\\.invalid");
        for (String rota : List.of("/api/auth/esqueci-a-senha", "/api/auth/reenviar-confirmacao")) {
            assertThat(mvc.post().uri(rota).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + demo.email() + "\"}")
                    .exchange()).hasStatus(202);
        }
        // Antes de encerrar: o encerrar apaga os tokens em cascata, e a contagem depois dele seria zero de qualquer jeito.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tokens_email WHERE usuario_id = ?", Long.class, demo.id())).isZero();
        assertThat(api.acao(demo, "/api/demo/encerrar")).hasStatus(204);
        caixaDeEntrada.aguardarEnvios();
        assertThat(caixaDeEntrada.mensagensPara(demo.email())).isEmpty();
    }

    @Test
    void soADemonstracaoExportaSemSenha() {
        UsuarioDeTeste demo = demo(criar("10.9.7.1"));
        UsuarioDeTeste comum = usuariosDeTeste.criar();
        assertThat(exportar(demo, "{\"formato\":\"CSV\"}")).hasStatus(200);
        for (String corpo : List.of("{\"formato\":\"CSV\"}", "{\"formato\":\"CSV\",\"senhaAtual\":\"\"}")) {
            MvcTestResult semSenha = exportar(comum, corpo);
            assertThat(semSenha).hasStatus(400);
            assertThat(semSenha).bodyJson().extractingPath("campos[0].campo").isEqualTo("senhaAtual");
            assertThat(semSenha).bodyJson().extractingPath("campos[0].mensagem").isEqualTo("Informe a senha atual.");
        }
        assertThat(exportar(comum, "{\"formato\":\"CSV\",\"senhaAtual\":\"" + comum.senha() + "\"}")).hasStatus(200);
    }

    @Test
    void oUsuarioComumNaoEncerraDemonstracao() {
        UsuarioDeTeste comum = usuariosDeTeste.criar();
        assertThat(api.acao(comum, "/api/demo/encerrar")).hasStatus(404).bodyJson().extractingPath("detail")
                .isEqualTo("Demonstração não encontrada.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE id = ?", Long.class, comum.id())).isEqualTo(1);
        assertThat(api.json(api.get(comum, "/api/usuarios/me")).get("demo").isNull()).isTrue();
    }

    @Test
    void umaDemonstracaoNaoVeAOutra() {
        UsuarioDeTeste a = demo(criar("10.9.8.1"));
        UsuarioDeTeste b = demo(criar("10.9.8.2"));
        long contaDeB = api.json(api.get(b, "/api/contas")).get("ativas").get(0).get("id").asLong();
        assertThat(api.get(a, "/api/contas/{id}", contaDeB)).hasStatus(404);
        MvcTestResult encerrada = api.acao(a, "/api/demo/encerrar");
        assertThat(encerrada).hasStatus(204);
        String apagaOCookie = encerrada.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(apagaOCookie).startsWith("flux_renovacao=;").contains("Path=/api/auth");
        assertThat(maxAge(apagaOCookie)).isZero();
        assertThat(api.get(b, "/api/contas/{id}", contaDeB)).hasStatus(200);
    }

    @Test
    void aConfiguracaoPublicaDizQueADemonstracaoEstaLigada() {
        assertThat(mvc.get().uri("/api/publico/configuracao").exchange()).hasStatus(200).bodyJson().extractingPath("demo")
                .isEqualTo(true);
    }

    private MvcTestResult criar(String ip) {
        return mvc.post().uri("/api/auth/demo").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{}").exchange();
    }

    private UsuarioDeTeste demo(MvcTestResult resposta) {
        assertThat(resposta).hasStatus(200);
        JsonNode sessao = api.json(resposta);
        return new UsuarioDeTeste(sessao.get("usuario").get("id").asLong(), sessao.get("usuario").get("email").asString(), null,
                sessao.get("tokenAcesso").asString());
    }

    private MvcTestResult renovar(String token) {
        return mvc.post().uri("/api/auth/renovar").cookie(new Cookie("flux_renovacao", token)).exchange();
    }

    private MvcTestResult exportar(UsuarioDeTeste usuario, String corpo) {
        return mvc.post().uri("/api/minha-conta/exportacao").header(HttpHeaders.AUTHORIZATION, "Bearer " + usuario.tokenAcesso())
                .contentType(MediaType.APPLICATION_JSON).content(corpo).exchange();
    }

    private long ativas() {
        return jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE demo_expira_em > now()", Long.class);
    }

    /** Demonstrações de mentira, só a linha em usuarios, até {@code alvo} ativas. */
    private void encherAte(int alvo) {
        jdbc.update("""
                INSERT INTO usuarios (nome, email, senha_hash, email_confirmado_em, termos_versao, termos_aceitos_em, demo_expira_em)
                SELECT 'Visitante', 'demo-falsa-' || n || '@demo.invalid', 'x', now(), '1', now(), now() + interval '1 day'
                FROM generate_series(1, ?) n""", alvo - (int) ativas());
    }

    private static long maxAge(String cookie) {
        for (String parte : cookie.split(";")) {
            if (parte.strip().startsWith("Max-Age=")) {
                return Long.parseLong(parte.strip().substring("Max-Age=".length()));
            }
        }
        throw new IllegalStateException("Sem Max-Age: " + cookie);
    }

    private static String valor(String cookie) {
        return cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
    }
}
