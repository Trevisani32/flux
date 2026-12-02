package com.flux.orcamento.interno.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resposta de GET /api/orcamento (Fatia 07d, ADR 0025). Os meses são "2026-11"; os valores vêm prontos, sem sinal e com
 * escala 2 (ADR 0002), e o percentual com 1 casa. O web não faz conta: mostra o que vem.
 *
 * <ul>
 *   <li>{@code mes} é o mostrado (o pedido, ou o atual quando o pedido está fora de {@code primeiroMes} a {@code ultimoMes});
 *       {@code editavel}: o mês atual e os seguintes;</li>
 *   <li>{@code resumo} é nulo no mês sem limite; aí {@code categorias} vem vazia, e {@code copia} diz o que dá para copiar
 *       (nula num mês passado ou sem nada para copiar);</li>
 *   <li>{@code categorias}: as linhas com limite, da mais apertada para a mais folgada; {@code fora}: o gasto sem limite;
 *       {@code resumo.gasto} + {@code fora.total} = {@code despesasDoMes}, as despesas do mês em Relatórios.</li>
 * </ul>
 */
public record OrcamentoResponse(String mes, String mesAtual, String primeiroMes, String ultimoMes, boolean editavel, Resumo resumo,
                                List<Linha> categorias, Fora fora, BigDecimal despesasDoMes, Copia copia) {

    /** Decisão 43, pelo percentual mostrado: abaixo de 80,0; de 80,0 a 99,9; de 100,0 em diante. */
    public enum Nivel {
        DENTRO,
        PERTO,
        PASSOU
    }

    /**
     * O total das linhas: {@code limites} conta todos os limites do mês (as subcategorias dentro de uma principal com limite
     * também), e {@code orcado} soma só as linhas, sem contar duas vezes. {@code perto} conta as linhas de 80,0% em diante que
     * não passaram do limite (as de 100,0% no limite também); {@code acima}, as que passaram.
     */
    public record Resumo(int limites, BigDecimal orcado, BigDecimal gasto, BigDecimal previsto, BigDecimal percentual,
                         Nivel nivel, BigDecimal sobra, BigDecimal passou, BigDecimal passaComPrevisto, int perto, int acima) {
    }

    /**
     * Uma linha: a principal com limite (com as subcategorias dentro), a subcategoria com limite cuja principal não tem
     * ({@code nomeDaPrincipal} preenchido) ou, dentro de uma principal, a subcategoria ou o "Direto em" ({@code direto}, com
     * o id da principal). Sem limite, {@code limite}, {@code percentual}, {@code nivel}, {@code sobra}, {@code passou} e
     * {@code passaComPrevisto} são nulos. {@code sobra} e {@code passou}: um dos dois é zero. {@code passaComPrevisto}: o
     * quanto o gasto mais o previsto passa do limite, ou nulo.
     */
    public record Linha(Long id, String nome, String nomeDaPrincipal, boolean arquivada, boolean direto, BigDecimal limite,
                        BigDecimal gasto, BigDecimal previsto, BigDecimal percentual, Nivel nivel, BigDecimal sobra,
                        BigDecimal passou, BigDecimal passaComPrevisto, List<Linha> subcategorias) {
    }

    /** O gasto que nenhuma linha cobre, por principal, mais "Sem categoria" ({@code id} nulo). */
    public record Fora(BigDecimal total, List<CategoriaFora> categorias) {
    }

    public record CategoriaFora(Long id, String nome, boolean arquivada, BigDecimal valor) {
    }

    /**
     * Decisão 41: o último mês com limite antes deste; {@code limites} e {@code orcado} são os do que será copiado (só as
     * categorias ativas), e {@code arquivadas}, os limites que ficam fora.
     */
    public record Copia(String mes, int limites, BigDecimal orcado, int arquivadas) {
    }
}
