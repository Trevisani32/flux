# ADR 0025 — Orçamento

- **Status:** Aceito. Complementa os ADRs 0012, 0020, 0021 e 0022.
- **Data:** 2026-12-02

## Contexto

O produto pede limites mensais por categoria (módulo 11). O gasto precisa bater com Relatórios (ADR 0020) e o previsto vem
das recorrências calculadas (ADR 0022).

## Decisão

- A V12 cria a tabela `orcamentos`, com um limite por mês e categoria de despesa; a categoria é uso com `RESTRICT`.
- O módulo `orcamento` lê o gasto pela `LancamentosDoOrcamento` (a regra de Relatórios), o previsto pela
  `RecorrenciasConsulta` (o do cartão no mês da fatura) e as categorias pela consulta delas. Nenhum módulo depende dele.
- O cálculo é puro: linhas, total orçado sem contar duas vezes, percentual de uma casa com `HALF_UP`, nível pelo percentual
  mostrado e o grupo "Fora do orçamento".
- A faixa vai do primeiro mês com dados ou orçamento até doze meses à frente; só o atual e os futuros podem ser escritos.
- A cópia usa o último mês com orçamento e não leva categorias arquivadas. O `PUT` substitui o mês inteiro sob a trava de
  categorias.
- Nada calculado é gravado.

## Alternativas consideradas

- Contar só o gasto até hoje.
- Permitir orçamento apenas nas categorias principais.
- Repetir automaticamente um orçamento padrão.
- Editar meses passados.
- Colocar o orçamento em `relatorios`, por SQL; o previsto é calculado em Java.

## Consequências

A consulta das despesas por categoria existe em `relatorios` (SQL, vários meses) e em `lancamentos` (JPQL, um mês), e um
teste de integração compara as duas. O mês com limite faz dezesseis consultas fixas. Arquivar a categoria não apaga o
limite, que continua no mês com a pílula.
