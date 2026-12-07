package com.flux.acesso.interno.dto;

import java.time.Instant;

/** {@code demo}: nulo no usuário comum (Fatia 08a). */
public record UsuarioResponse(Long id, String nome, String email, Demo demo) {

    /** Quando a demonstração começou e quando ela será apagada. */
    public record Demo(Instant criadaEm, Instant expiraEm) {
    }
}
