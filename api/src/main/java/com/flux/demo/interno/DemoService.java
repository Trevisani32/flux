package com.flux.demo.interno;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.flux.acesso.UsuariosDaDemo;
import com.flux.compartilhado.erro.RecursoNaoEncontradoException;
import com.flux.compartilhado.limite.LimiteDeTentativas;
import com.flux.compartilhado.texto.TextoComparavel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fatia 08a (ADR 0026): criar, encerrar e limpar as demonstrações. */
@Service
public class DemoService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DemoService.class);
    static final int DEMOS_POR_HORA_POR_IP = 3;
    /** O destino de um exemplo: o ativo com o nome do roteiro (o nome ativo é único por usuário). */
    static final String CONTA_ATIVA = "SELECT id FROM contas WHERE usuario_id = ? AND nome_chave = ? AND arquivada_em IS NULL";
    static final String CARTAO_ATIVO = "SELECT id FROM cartoes WHERE usuario_id = ? AND nome_chave = ? AND arquivado_em IS NULL";

    private final UsuariosDaDemo usuarios;
    private final GravacaoDaDemo gravacao;
    private final LimiteDeTentativas limite;
    private final PropriedadesDemo propriedades;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public DemoService(UsuariosDaDemo usuarios, GravacaoDaDemo gravacao, LimiteDeTentativas limite, PropriedadesDemo propriedades,
                       JdbcTemplate jdbc, Clock clock) {
        this.usuarios = usuarios;
        this.gravacao = gravacao;
        this.limite = limite;
        this.propriedades = propriedades;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** 429 (limite por IP), 503 (teto) ou a sessão da demonstração nova, com os 12 meses gravados. Tudo ou nada. */
    @Transactional
    public UsuariosDaDemo.SessaoAberta criar(String ip) {
        String chave = "demo:ip:" + ip;
        if (propriedades.limitePorIp()) {
            try {
                limite.consumir(chave, DEMOS_POR_HORA_POR_IP, Duration.ofHours(1));
            } catch (RuntimeException ex) {
                LOGGER.info("Demonstração recusada: limite por IP.");
                throw ex;
            }
        }
        try {
            usuarios.travarCriacao();
            Instant agora = Instant.now(clock);
            long ativas = usuarios.contarAtivas(agora);
            if (ativas >= propriedades.teto()) {
                LOGGER.info("Demonstração recusada: teto de {}.", propriedades.teto());
                throw new DemoCheiaException();
            }
            long inicio = System.nanoTime();
            long usuarioId = usuarios.criar(agora, agora.plus(propriedades.duracao()));
            // O dia do roteiro sai do mesmo instante do criado_em: os extratos de exemplo refazem o roteiro a partir dele.
            gravacao.gravar(usuarioId, RoteiroDaDemo.para(LocalDate.ofInstant(agora, clock.getZone())), agora, clock.getZone());
            UsuariosDaDemo.SessaoAberta sessao = usuarios.abrirSessao(usuarioId);
            LOGGER.info("Demonstração criada (ativas: {} de {}) em {} ms.", ativas + 1, propriedades.teto(),
                    (System.nanoTime() - inicio) / 1_000_000);
            return sessao;
        } catch (RuntimeException ex) {
            if (propriedades.limitePorIp()) {
                limite.devolver(chave);
            }
            throw ex;
        }
    }

    @Transactional
    public String encerrar(long usuarioId) {
        usuarios.encerrar(usuarioId);
        return usuarios.cookieLimpo();
    }

    @Transactional
    public int apagarVencidas() {
        int apagadas = usuarios.apagarVencidas(Instant.now(clock));
        if (apagadas > 0) {
            LOGGER.info("{} demonstrações vencidas apagadas.", apagadas);
        }
        return apagadas;
    }

    /** Os extratos de exemplo do dia em que a demonstração foi criada, com o destino ativo de cada um; 404 se não é demo. */
    @Transactional(readOnly = true)
    public List<ExemploResponse> exemplos(long usuarioId) {
        return ExemplosDaDemo.de(roteiro(usuarioId)).stream().map(arquivo -> {
            Long destino = jdbc.query(arquivo.cartao() ? CARTAO_ATIVO : CONTA_ATIVA, (linha, n) -> linha.getLong(1), usuarioId,
                    TextoComparavel.chave(arquivo.destino())).stream().findFirst().orElse(null);
            return new ExemploResponse(arquivo.nome(), arquivo.formato(), arquivo.cartao() ? "CARTAO" : "CONTA",
                    arquivo.cartao() ? null : destino, arquivo.cartao() ? destino : null, arquivo.destino(),
                    arquivo.cartao() ? arquivo.fatura().toString() : null, arquivo.inicio(), arquivo.fim(), arquivo.linhas().size());
        }).toList();
    }

    /** Um extrato de exemplo pelo nome; 404 se não é demo ou se o nome não é de um dos dois. */
    @Transactional(readOnly = true)
    public ExemplosDaDemo.Arquivo exemplo(long usuarioId, String nome) {
        return ExemplosDaDemo.chamado(roteiro(usuarioId), nome)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Exemplo não encontrado."));
    }

    private RoteiroDaDemo roteiro(long usuarioId) {
        Instant criadaEm = usuarios.criadaEm(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Demonstração não encontrada."));
        return RoteiroDaDemo.para(LocalDate.ofInstant(criadaEm, clock.getZone()));
    }
}
