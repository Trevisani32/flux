package com.flux.orcamento.interno;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Um limite de gasto de uma categoria de despesa num mês (Fatia 07d). A natureza fica no banco, com o padrão DESPESA. */
@Entity
@Table(name = "orcamentos")
public class Orcamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false)
    private LocalDate mes;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal limite;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected Orcamento() {
    }

    public Orcamento(Long usuarioId, LocalDate mes, Long categoriaId, BigDecimal limite, Instant agora) {
        this.usuarioId = usuarioId;
        this.mes = mes;
        this.categoriaId = categoriaId;
        this.limite = limite;
        this.criadoEm = agora;
        this.atualizadoEm = agora;
    }

    /** Troca o limite só quando o valor muda. */
    void alterar(BigDecimal novo, Instant agora) {
        if (limite.compareTo(novo) != 0) {
            limite = novo;
            atualizadoEm = agora;
        }
    }

    public Long getId() {
        return id;
    }

    public LocalDate getMes() {
        return mes;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }

    public BigDecimal getLimite() {
        return limite;
    }
}
