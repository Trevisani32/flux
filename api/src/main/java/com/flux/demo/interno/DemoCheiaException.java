package com.flux.demo.interno;

/** O teto de demonstrações ativas foi alcançado: 503, com Retry-After do intervalo da limpeza. */
class DemoCheiaException extends RuntimeException {

    DemoCheiaException() {
        super("A demonstração está cheia agora.");
    }
}
