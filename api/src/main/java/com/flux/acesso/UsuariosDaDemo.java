package com.flux.acesso;

import java.time.Instant;
import java.util.Optional;

/**
 * Fatia 08a (ADR 0026): o que o módulo demo pede ao acesso. O usuário demo é um usuário comum com
 * {@code demo_expira_em} preenchido: e-mail {@code demo-<16 hex>@demo.invalid}, nome "Visitante", o hash de uma senha
 * aleatória que ninguém conhece e o aceite dos termos em vigor. Tudo roda na transação de quem chama.
 */
public interface UsuariosDaDemo {

    /** Trava a criação de demonstrações até o fim da transação: a contagem do teto e a criação ficam juntas. */
    void travarCriacao();

    /** As demonstrações que ainda não venceram. */
    long contarAtivas(Instant agora);

    /** Grava o usuário demo e publica o UsuarioCriado (as categorias padrão entram na mesma transação). Devolve o id. */
    long criar(Instant agora, Instant expiraEm);

    /** A sessão do usuário demo, como no entrar, mas presa ao vencimento dele. */
    SessaoAberta abrirSessao(long usuarioId);

    /** Apaga a demonstração do usuário agora, em cascata e sem e-mail. 404 se ele não existe ou não é demo. */
    void encerrar(long usuarioId);

    /** Apaga, em cascata, as demonstrações vencidas até {@code agora}; nunca toca o usuário comum. */
    int apagarVencidas(Instant agora);

    /** Quando a demonstração foi criada (o dia do roteiro dela); vazio para o usuário comum ou inexistente. */
    Optional<Instant> criadaEm(long usuarioId);

    /** O Set-Cookie que apaga o cookie de renovação. */
    String cookieLimpo();

    /**
     * O corpo do entrar ({@code SessaoResponse} do acesso, que o Jackson escreve pelo tipo real) e o Set-Cookie da
     * renovação, com o Max-Age do que falta para a demonstração vencer.
     */
    record SessaoAberta(Object corpo, String cookie) {
    }
}
