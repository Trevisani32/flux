package com.flux.orcamento.interno.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** Corpo de PUT /api/orcamento/limites (Fatia 07d, decisão 45): os limites do mês inteiro; a categoria que não vem fica sem. */
public record SalvarLimitesRequest(
        @NotNull(message = "Informe os limites.") List<@NotNull(message = "Informe o limite.") @Valid Limite> limites) {

    public record Limite(
            @NotNull(message = "Escolha a categoria.") Long categoriaId,
            @NotNull(message = "Informe o limite.") @DecimalMin(value = "0.01", message = "O limite precisa ser maior que zero.")
            @Digits(integer = 13, fraction = 2, message = "Use até 2 casas decimais e até 13 dígitos antes da vírgula.")
            BigDecimal limite) {
    }
}
