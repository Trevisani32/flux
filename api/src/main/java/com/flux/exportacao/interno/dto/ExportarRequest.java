package com.flux.exportacao.interno.dto;

import com.flux.exportacao.interno.Formato;
import jakarta.validation.constraints.NotNull;

/** {@code senhaAtual}: obrigatória para o usuário comum, conferida no acesso; a demonstração não tem (Fatia 08a). */
public record ExportarRequest(
        @NotNull(message = "Informe o formato.") Formato formato,
        String senhaAtual) {
}
