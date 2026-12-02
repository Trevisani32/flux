# ADR 0024 — Ligação da importação com as recorrências

- **Status:** Aceito. Complementa os ADRs 0014, 0019 e 0022.
- **Data:** 2026-11-27

## Contexto

A revisão da importação não guarda nada (ADR 0014) e as ocorrências das recorrências são calculadas (ADR 0022). Uma
linha do banco que correspondia a uma recorrência entrava como nova, enquanto a ocorrência continuava prevista.

## Decisão

- O módulo `importacao` depende de `recorrencias` pela API pública `RecorrenciasNaImportacao`.
- A sugestão é um a um, por dias e depois diferença de valor, com os desempates definidos; só participa da sugestão a
  linha que vem marcada.
- A categoria da recorrência fica entre a escolha à mão e a regra de categorização.
- A confirmação grava os lançamentos ou compras antes das ligações. As ligações são conferidas de novo sob a trava de
  recorrências, a última da ordem global; o que é lido antes da trava vem por projeção.
- A ligação que não serve mais sai sem erro e conta em `ligacoesPerdidas`: é a segunda exceção à regra do `422` para um
  id no corpo que não serve. O ADR 0014 registra a primeira, o restaurar, que chama de única; este ADR só acrescenta a
  segunda, sem reescrevê-lo.
- A provável da confirmação à mão vale no extrato e na fatura, um a um, na ordem da ligação.
- Nenhuma tabela nova é criada. Desfazer a importação devolve a ocorrência pela FK `CASCADE`.

## Alternativas consideradas

- Exigir valor exato, como a provável duplicada já existente.
- Aplicar a regra de categorização antes da recorrência.
- Guardar a revisão no servidor.
- Recusar com `422` a ligação que não serve mais.
- Comparar primeiro a diferença de valor.

## Consequências

A prévia fica um pouco mais lenta por ler uma vez as ocorrências visíveis, mas a escolha olha só os sete dias de cada
linha. `gravar` e `gravarNaFatura` devolvem os ids por linha, e `ExistenteNoCartao` passa a levar a compra. A tolerância
de 50% da recorrência variável pode sugerir uma linha vizinha; o seletor permite corrigir a escolha.
