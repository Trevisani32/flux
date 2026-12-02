package com.flux.lancamentos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * O que o orçamento (Fatia 07d, ADR 0025) pede aos lançamentos: as despesas do mês por categoria, com a regra de Relatórios,
 * a data do primeiro dado e a fatura em que cai cada compra prevista no cartão. Só lê, com um número fixo de consultas por
 * chamada.
 */
public interface LancamentosDoOrcamento {

    /**
     * Decisão 42: as despesas do mês por categoria, sem sinal e com escala 2, com a regra de Relatórios (ADR 0020): os
     * lançamentos de despesa com a data no mês, inclusive os de data futura e as parcelas de fatura (que têm a data do
     * vencimento), de contas e cartões ativos ou arquivados, sem os importados ignorados. O estorno é receita, e a
     * transferência e o pagamento de fatura têm outro tipo: ficam de fora. {@code categoriaId} nulo é "Sem categoria". Só as
     * categorias com gasto, sem ordem definida. Uma consulta.
     */
    List<DespesaDaCategoria> despesas(Long usuarioId, YearMonth mes);

    /**
     * Decisão 40: a data do primeiro dado, como em Relatórios: o saldo inicial mais antigo das contas (ativas ou arquivadas)
     * ou o lançamento mais antigo, sem os ignorados; nula sem conta nem lançamento.
     */
    LocalDate primeiraData(Long usuarioId);

    /**
     * Decisão 21 da Fatia 07a: o primeiro dia em que uma compra pode cair numa fatura que vence em {@code mes}: o início da
     * fatura daquele mês de cada cartão do usuário (ativo ou arquivado), pelas faturas gravadas, ou o dia 1 do mês, o que
     * vier antes.
     */
    LocalDate inicioDasFaturas(Long usuarioId, YearMonth mes);

    /**
     * Decisão 21 da Fatia 07a: o mês da fatura (o do vencimento) em que cai cada compra, pelas faturas gravadas, com os
     * ajustes de fechamento, como uma compra de verdade; na mesma ordem. O cartão que não é do usuário dá nulo.
     */
    List<YearMonth> mesesDasFaturas(Long usuarioId, List<CompraNoCartao> compras);

    /** O gasto de uma categoria no mês, positivo e com escala 2; {@code categoriaId} nulo é "Sem categoria". */
    record DespesaDaCategoria(Long categoriaId, BigDecimal valor) {
    }

    /** Uma compra prevista: o cartão e a data da compra. */
    record CompraNoCartao(Long cartaoId, LocalDate data) {
    }
}
