# produto.md — Flux

> Este arquivo guarda as regras de negócio e os módulos. As
> decisões de arquitetura ficam em [`decisoes/`](decisoes/).

## Visão

Sistema web de finanças pessoais com dois objetivos de mesmo peso:

1. **Uso real.** Controlar contas, cartões e orçamento no dia a dia, digitando o
   mínimo possível. Para isso existem a importação de extratos e a categorização
   automática.
2. **Portfólio público.** O código fica aberto no GitHub e há uma demonstração
   navegável com dados fictícios.

O que isso exige do produto:

- Nenhum dado financeiro real entra no repositório: extratos, prints e seeds são
  sempre fictícios.
- O sistema é multiusuário e isola os dados de cada usuário desde a primeira
  versão ([ADR 0007](decisoes/0007-multiusuario-isolamento.md)).
- Ele é tratado como **um produto para qualquer pessoa**: cadastro, confirmação de
  e-mail, recuperação de senha, termos de uso e os direitos da LGPD (excluir a
  conta e exportar os dados). A instância do dono é só mais um usuário
  ([ADR 0009](decisoes/0009-contas-de-usuario-publicas.md)).
- Toda tela precisa funcionar bem com os dados fictícios da demonstração.

## Usuários

| Perfil | Como entra | O que vê |
|---|---|---|
| Usuário cadastrado | Cria a conta pelo cadastro público e confirma o e-mail | Só os próprios dados |
| Usuário inicial | É criado na subida da aplicação a partir de variáveis de ambiente, já com o e-mail confirmado. É assim que o dono entra numa instância com o cadastro desligado | Só os próprios dados |
| Visitante da demo | Botão "Entrar como demo" ou o link /demo, só na instância com APP_DEMO=true. Não informa nome, e-mail nem senha | Um usuário temporário só dele, com 12 meses de dados fictícios, apagado em 24 horas |

- O cadastro público é controlado pela variável `APP_CADASTRO_PUBLICO`. Na
  demonstração fica ligado; na instância do dono, ele decide.
- Não há papéis (admin, colaborador): todo usuário é igual e só enxerga o que é dele.

## Regras gerais

- **Moeda:** só real (BRL). Valores têm 2 casas decimais e são tratados como
  decimal exato, nunca ponto flutuante ([ADR 0002](decisoes/0002-representacao-dinheiro.md)).
- **Datas:** lançamentos têm data sem hora. "Hoje" é calculado no fuso
  `America/Sao_Paulo`.
- **Formatação:** a interface usa pt-BR (R$ 1.234,56 e 06/11/2026).
  - Nos lançamentos, entradas aparecem com "+" e saídas com "−", e a cor só
    reforça o sinal. Transferências entre contas próprias aparecem sem sinal
    e em cor neutra.
  - Saldos aparecem sem "+" e, quando negativos, com "−" (em vermelho).
  - Totais de despesa em relatórios seguem o
    [ADR 0002](decisoes/0002-representacao-dinheiro.md): aparecem sem sinal
    ("gastou R$ 50", não "−R$ 50").
  - Um valor ausente aparece como "—".
- **Isolamento:** um usuário nunca lê nem altera dado de outro. Pedir um recurso de
  outro usuário dá a mesma resposta que pedir um que não existe.
- **Exclusão:** registros com histórico são arquivados, não apagados. A regra de
  cada módulo está abaixo. A exceção é a exclusão da conta de usuário, que apaga
  tudo de forma definitiva (LGPD).

## Glossário

| Termo | Significado |
|---|---|
| Conta | Lugar onde o dinheiro fica: conta corrente, poupança, carteira ou investimento |
| Lançamento | Uma movimentação com data, descrição e valor, numa conta ou numa fatura |
| Categoria | Classificação do lançamento (Mercado, Salário…), com até dois níveis |
| Transferência | Dinheiro que passa de uma conta sua para outra. Não é receita nem despesa |
| Cartão | Cartão de crédito com limite, dia de fechamento e dia de vencimento |
| Fatura | O conjunto de lançamentos de um cartão que vencem num mesmo mês |
| Parcelamento | Compra no cartão dividida em N parcelas, uma por fatura |
| Estorno | Crédito numa fatura de cartão, que abate o total dela |
| Pagamento de fatura | Dinheiro que sai de uma conta para pagar a fatura de um cartão. Não é despesa: a despesa é a compra |
| Importação | Leitura de um extrato de conta ou de uma fatura de cartão, em OFX ou CSV, que vira lançamentos |
| Regra de categorização | "Se a descrição contém X, use a categoria Y" |
| Recorrência | Lançamento que se repete (salário, aluguel, assinatura) |
| Previsto / efetivado | Previsto é algo que ainda vai acontecer. Efetivado já aconteceu e conta no saldo |
| Orçamento | Limite mensal de gasto por categoria |
| Projeção | Saldo esperado nos próximos dias, somando o que está previsto |

## Módulos

### 1. Acesso e conta de usuário — Fatias 00 e 02

**Entregue na Fatia 00:**

- Login com e-mail e senha. A sessão usa um token de acesso curto, renovado
  automaticamente ([ADR 0008](decisoes/0008-autenticacao.md)).
- Sair encerra a sessão no servidor, não só no navegador.
- O usuário inicial é criado na subida da aplicação quando as variáveis
  `USUARIO_INICIAL_*` estão definidas e o e-mail ainda não existe. O e-mail
  precisa ser aceito pelos mesmos critérios do login, e a senha precisa seguir a
  regra de senha. Se não, a aplicação não sobe e informa o motivo, em vez de criar
  um usuário que não consegue entrar.
- O usuário pode trocar a própria senha, informando a atual. A troca encerra
  todas as sessões abertas.
- A nova senha precisa ter de 10 a 72 caracteres. O máximo vem do BCrypt, que só
  considera 72 bytes: com acentos, o limite efetivo é um pouco menor, e o sistema
  avisa quando a senha é longa demais.
- O e-mail é guardado em minúsculas e sem espaços nas pontas.
- Errar o e-mail ou errar a senha dá a mesma mensagem: "E-mail ou senha inválidos".

   **Fatia 02** ([ADR 0009](decisoes/0009-contas-de-usuario-publicas.md) e
   [ADR 0011](decisoes/0011-limite-de-tentativas-e-envio-de-email.md)):

   - **Cadastro:**
     - campos: nome (até 120 caracteres), e-mail e senha (mesma regra da troca de
       senha), mais o aceite dos termos de uso e da política de privacidade. O
       aceite fica registrado com a versão dos textos e a data;
     - só existe quando `APP_CADASTRO_PUBLICO=true`. Desligado, a tela volta para o
       Entrar, o Entrar não mostra "Criar conta" e o endpoint responde `404`.
   - **Confirmação de e-mail:**
     - o cadastro envia um link de confirmação, que vale 24 horas e pode ser usado
       uma vez. Pedir um link novo invalida o anterior;
     - o link confirma e mostra o botão "Entrar": ele não faz login;
     - sem confirmar, o login responde "Confirme seu e-mail para entrar.", mas só
       quando a senha está certa, e oferece reenviar o link;
     - cadastros não confirmados em 7 dias são apagados.
   - **Cadastro com e-mail que já existe:** a tela mostra a mesma resposta de sucesso
     ("Enviamos um link para o seu e-mail").
     - Se a conta já confirmou o e-mail, o dono recebe um aviso de que alguém tentou
       criar uma conta com ele. Assim o cadastro não revela quais e-mails estão em uso.
     - Se a conta ainda não confirmou, vai um link de confirmação novo, como no
       reenvio. O cadastro existente continua como está (nome, senha e aceite do
       primeiro pedido).
   - **Esqueci a senha:**
     - a pessoa informa o e-mail e recebe um link de redefinição, que vale 30 minutos
       e pode ser usado uma vez;
     - a resposta da tela é sempre a mesma, exista ou não o e-mail;
     - redefinir a senha encerra todas as sessões, invalida outros links pendentes e
       cancela a troca de e-mail pendente. Como o link chegou naquele endereço,
       redefinir também confirma o e-mail.
   - **Perfil (Minha conta):**
     - editar o nome;
     - trocar o e-mail: pede a senha atual; o novo só passa a valer depois de
       confirmado pelo link enviado a ele (24 horas, uso único), e o e-mail atual
       recebe um aviso já no pedido. Se o e-mail novo já for de outra conta, a tela
       responde igual, mas nenhum link é enviado e o dono desse endereço não é
       avisado: a troca não revela quais e-mails têm conta;
     - trocar a senha (já existe desde a Fatia 00).
   - **Excluir minha conta:** pede a senha atual e apaga o usuário e todos os dados
     dele, de forma definitiva. O e-mail recebe a confirmação da exclusão.
   - **Termos de uso e política de privacidade:** páginas públicas, em linguagem
     simples, na versão `2026-11-24` (a Fatia 06b trocou a frase da portabilidade;
     quem aceitou a anterior não aceita de novo, porque a mudança só acrescenta um
     direito). Mudar o texto é mudar a versão. O nome e o e-mail do responsável pela
     instância vêm de `APP_CONTROLADOR_NOME` e `APP_CONTROLADOR_EMAIL`; com o cadastro
     ligado, os dois são obrigatórios.
   - **Limite de tentativas:**

     | Ação | Por e-mail | Por IP |
     |---|---|---|
     | Entrar (só as tentativas erradas contam) | 10 em 15 min | 50 em 15 min |
     | Criar conta | 3 por hora | 10 por hora |
     | Reenviar confirmação | 3 por hora | 10 por hora |
     | Esqueci a senha | 3 por hora | 10 por hora |
     | Redefinir senha | — | 10 em 15 min |
     | Entrar como demo (só com APP_DEMO=true) | — | 3 por hora |
     | Conferir a senha atual (trocar senha, trocar e-mail, excluir conta, exportar os dados; a certa também conta) | 10 em 15 min, por usuário | — |
     | Pedir a troca de e-mail (além da senha atual) | 3 por hora por endereço novo e 3 por hora por conta | — |

     - quando o limite estoura, a resposta é "Muitas tentativas. Tente de novo em
       alguns minutos.";
     - os contadores ficam só na memória do servidor;
     - não há desafio anti-robô (captcha) por enquanto.
   - **E-mails:** em português, com o nome do produto e um link. Nunca levam senha
     nem dado financeiro. Saem depois que a operação é gravada; se o envio falhar,
     são reenviados. Tratam a pessoa pelo primeiro nome só quando ele tem apenas
     letras, apóstrofos e hífens; senão, por "Usuário".


**Exportar meus dados** (Fatia 06b, [ADR 0021](decisoes/0021-exportacao-dos-dados.md)):

- fica em Minha conta, antes de “Excluir minha conta”; o diálogo de exclusão oferece
  exportar antes de apagar;
- pede a senha atual (na demonstração, não: módulo 13) e usa o mesmo limite de conferência das operações da conta;
- o JSON completo leva os dados gravados, ligados pelos ids, com valores com sinal,
  datas ISO, horários em UTC e listas por id. Ficam fora senha, sessões, links,
  hashes e chaves internas; o próprio arquivo explica isso em `foraDoArquivo`;
- o CSV só dos lançamentos abre no Excel em português: UTF-8 com BOM, `;`, vírgula
  decimal, `DD/MM/AAAA`, CRLF, parcela “1 de 3” e apóstrofo antes de fórmula. Os
  lançamentos ignorados não entram;
- o arquivo é gerado aos poucos, sem montar tudo na memória.

### 2. Contas — Fatia 03a
- Tipos: `CORRENTE`, `POUPANCA`, `CARTEIRA` (dinheiro em espécie) e `INVESTIMENTO`
  (só o saldo, sem cotação). O tipo pode mudar depois de criada a conta.
- Campos: nome (até 60 caracteres), tipo, saldo inicial, data do saldo inicial e cor
  (opcional, só visual).
- **Nome:** único entre as contas ativas do usuário, sem diferenciar maiúsculas,
  acentos e espaços nas pontas ("Poupança" e "poupanca " são o mesmo nome). Espaços
  repetidos no meio viram um só: "Conta   conjunta" é gravada como "Conta conjunta".
- **Saldo inicial:** é o saldo no começo do dia escolhido; os lançamentos desse dia
  entram no saldo. Pode ser negativo (cheque especial). Padrão: R$ 0,00 na data de
  hoje. A data não pode ser futura.
- O campo de valor aceita "1.234,56", "1234,56" e "-120", com até 2 casas decimais e
  até 13 dígitos antes da vírgula.
- **Saldo atual** = saldo inicial + soma dos lançamentos efetivados da conta com
  data até hoje ([ADR 0003](decisoes/0003-saldo-derivado.md)). Um lançamento com
  data futura só entra no saldo quando a data chegar.
- Um lançamento com data anterior à data do saldo inicial é recusado. O saldo inicial
  e a data podem ser editados, mas a data não pode passar do lançamento mais antigo da
  conta.
- O saldo pode ficar negativo (cheque especial). A interface mostra em vermelho, com "−".
- **Saldo total:** soma das contas ativas, inclusive as de investimento. Ao lado
  aparecem "Disponível" (corrente, poupança e carteira) e "Investimentos".
- **Cor:** de uma paleta fixa de 8 (Ouro, Laranja, Rosa, Roxo, Índigo, Azul, Ciano e
  Cinza), sem verde e vermelho, que indicam entrada e saída.
- **Arquivar:** a conta some dos seletores e do saldo total, mas o histórico continua
  nos relatórios. Se o saldo não for zero, o sistema avisa antes de arquivar; com saldo
  zero, arquiva direto e oferece "Desfazer". As regras de categorização só desta conta ficam
  pausadas até ela ser reativada. O cartão que ela paga continua com ela, e a tela de Cartões
  avisa (módulo 8).
- **Reativar:** a conta arquivada volta pela seção "Arquivadas". Se já houver uma conta
  ativa com o mesmo nome, a reativação é recusada. Conta arquivada não se edita.
- **Excluir:** só é permitido em conta sem lançamentos (os pagamentos de fatura contam), sem transferências e que não
  seja a conta de pagamento de um cartão. Senão, o sistema diz o motivo ("…porque tem 34 lançamentos e
  é a conta de pagamento de 1 cartão") e oferece arquivar. As regras de categorização só
  desta conta saem junto, e as outras regras sobem de posição.
- As contas aparecem em ordem alfabética. Cada usuário pode ter até 50 contas,
  contando as arquivadas.
- Cartão de crédito não é conta. Ele tem módulo próprio (módulo 8).
### 3. Categorias — Fatia 03a
- Cada categoria tem natureza `RECEITA` ou `DESPESA`, que nunca muda.
- São dois níveis: categoria principal e subcategoria. A subcategoria herda a natureza
  da principal. Uma subcategoria pode mudar de principal (na mesma natureza) ou virar
  principal; uma principal sem subcategorias pode virar subcategoria.
- Todo usuário novo recebe categorias padrão, gravadas junto com o usuário:
  - **Despesa:** Moradia (Aluguel, Condomínio, Contas da casa), Alimentação
    (Mercado, Restaurante, Delivery), Transporte (Combustível, App de transporte,
    Transporte público), Saúde, Educação, Lazer, Assinaturas, Compras,
    Impostos e taxas, Outras despesas.
  - **Receita:** Salário, Freelance, Rendimentos, Reembolsos, Outras receitas.
- **Nome:** até 60 caracteres, único entre as irmãs ativas (mesma natureza e mesma
  principal, ou entre as principais), com a mesma comparação das contas. Renomear é
  livre.
- Um lançamento pode ficar **sem categoria**, por exemplo um importado que nenhuma
  regra reconheceu. Nos relatórios, "Sem categoria" aparece como item próprio.
- Uma categoria principal com subcategorias também recebe lançamentos. Nos relatórios,
  o que foi lançado direto nela aparece como item próprio.
- **Arquivar:** categoria em uso pode ser arquivada. Arquivar a principal arquiva junto
  as subcategorias ativas; reativar a principal traz de volta as que foram arquivadas
  com ela. A subcategoria de uma principal arquivada não se reativa sozinha. As regras de
  categorização de uma categoria arquivada ficam pausadas até ela ser reativada. As
  recorrências de uma categoria arquivada ficam pausadas até ela ser reativada (módulo 10).
- **Excluir:** só se a categoria não tiver lançamentos, regras, recorrências nem orçamentos.
  Excluir a principal exclui as subcategorias junto. Com lançamentos, regras, recorrências ou limites de orçamento,
  o sistema diz quantos são e oferece arquivar.
- As categorias não têm ícone nem cor. Aparecem em ordem alfabética, e cada usuário
  pode ter até 200, contando as arquivadas.
### 4. Lançamentos — Fatia 03b

- Receita ou despesa numa conta ou numa fatura de cartão. Os de fatura, as parcelas das
  compras e os estornos, seguem as regras do módulo 8 (Fatia 05a). O pagamento de fatura (Fatia 05b) também é um
  lançamento da conta, com regras próprias no módulo 8: não é receita nem despesa.
- Campos: data, descrição (até 255 caracteres), valor, tipo (`RECEITA` ou `DESPESA`),
  categoria (opcional), conta e observação (opcional, até 1.000 caracteres).
- O usuário sempre digita o valor positivo. O sistema guarda com sinal: entrada
  positiva, saída negativa ([ADR 0002](decisoes/0002-representacao-dinheiro.md)).
- Valor zero não é permitido. O valor tem até 2 casas decimais e até 13 dígitos antes
  da vírgula.
- A categoria precisa ter a mesma natureza do lançamento. Uma despesa com
  categoria de receita é recusada. A categoria principal também recebe lançamentos.
- **Data:** a partir da data do saldo inicial da conta e até 12 meses depois de hoje.
  Um lançamento com data futura aparece na lista como "Futuro" e só entra no saldo
  quando a data chegar.
- **Conta arquivada:** não recebe lançamento novo, e os lançamentos dela ficam só para
  leitura até a conta ser reativada.
- **Categoria arquivada:** não pode ser escolhida, mas o lançamento que já a tem
  continua com ela e pode ser editado.
- Ao editar, despesa e receita trocam entre si; um lançamento não vira transferência,
  nem o contrário. Só o importado vira transferência, pela conversão (módulo 5).
- A origem é `MANUAL` ou `IMPORTADO` (Fatia 04a).
- **Lista:** um mês por vez, começando no mês atual e indo até 12 meses à frente,
  agrupada por dia, com o mais recente primeiro (no mesmo dia, o último cadastrado em
  cima). Há filtros por conta ou cartão (módulo 8), categoria (a principal inclui as
  subcategorias, e há "Sem categoria"), tipo (receitas, despesas, transferências ou pagamentos de fatura) e texto da
  descrição, sem diferenciar maiúsculas e acentos. O mês e os filtros ficam no endereço da página.
- **Previstos (Fatia 07a):** as ocorrências das recorrências aparecem no dia delas, do mês
  atual até 12 meses à frente (a atrasada, no mês dela, por até 60 dias), com "Previsto" ou
  "Atrasada" e com Confirmar e Pular; a do cartão, no vencimento da fatura em que cairia.
  Ficam fora das entradas, das saídas, do resultado e do saldo do dia; uma faixa diz quanto
  está previsto no mês (nos meses seguintes, com "Ver projeção"). Os filtros valem; "Transferências" e "Pagamentos de fatura" não os
  mostram; "Previstos" esconde todos (`?previstos=nao`). O lançamento confirmado por uma
  recorrência diz "da recorrência".
- **Totais do filtro:** entradas, saídas e resultado, só de receitas e despesas, inclusive as
  parcelas e os estornos dos cartões. Os lançamentos futuros do mês entram; os pagamentos de fatura, não.
- Com o filtro de uma conta, cada dia mostra o saldo da conta no fim do dia.
- Cada usuário pode ter até 1.000 lançamentos com data no mesmo mês e 100.000 no total;
  a transferência conta dois, e cada parcela de uma compra conta um, no mês dela.
- Lançamentos manuais podem ser editados e excluídos, com confirmação, menos os de conta
  arquivada. As regras dos importados estão no módulo de importação.

### 5. Transferências — Fatias 03b e 04c

- Movem dinheiro entre duas contas do usuário e não são receita nem despesa
  ([ADR 0004](decisoes/0004-transferencia-par-lancamentos.md) e
  [ADR 0013](decisoes/0013-lancamentos-e-transferencias.md)).
- Cada transferência lançada à mão gera dois lançamentos ligados, com a mesma data e o mesmo
  valor: saída na origem e entrada no destino.
- Não têm categoria. A descrição é opcional: vazia, fica "Transferência".
- A data precisa ser a partir da data do saldo inicial das duas contas.
- Editar ou excluir uma transferência altera os dois lançamentos juntos, e a edição
  pode trocar as contas. Com uma das contas arquivada, a transferência fica só para
  leitura.
- A conta de origem precisa ser diferente da de destino. Fatura de cartão não entra em
  transferência: o pagamento da fatura tem lançamento próprio (módulo 8).
- Na lista, cada transferência é uma linha, sem sinal e em cor neutra. Ficam fora dos
  totais de receita e despesa e dos gastos por categoria, mas entram no saldo das contas.
- **Conversão de importados (Fatia 04c),** ver [ADR 0016](decisoes/0016-conversao-de-importados-em-transferencia.md):
  - parte de um lançamento importado (receita ou despesa) que não foi excluído e está numa conta
    ativa, pelo "Converter em transferência" do lançamento ou pelo "Converter" do resultado da
    importação. Dois lançamentos lançados à mão não se convertem: exclua-os e crie a transferência;
  - o outro lado é um par ou um lançamento novo. O par tem o mesmo valor com o sinal oposto, fica
    em outra conta ativa, é receita ou despesa, lançada à mão ou importada, que não foi excluída nem
    está numa transferência, e tem até 5 dias de diferença; o mais perto da data vem primeiro. Sem
    par, "Lançar a entrada em outra conta" (ou a saída) cria o outro lado, à mão, com a mesma data e
    o valor oposto, numa conta ativa que já existia nessa data; ele conta nos limites de lançamentos;
  - os dois lados viram transferência e perdem a categoria. Cada um mantém a data, o valor, a conta,
    a observação, a descrição do extrato e a identificação da importação: reimportar o extrato
    continua dando "já importada". Uma descrição vale para os dois lados; vazia, fica "Transferência";
  - na lista, a convertida é uma linha, como a lançada à mão: sem filtro de conta, na data da saída;
    com o filtro de uma conta, na data do lado dela;
  - nela, só mudam a descrição e a observação, nos dois lados. Ela não tem "Excluir": "Desfazer
    transferência", com confirmação, volta os dois lados a despesa e receita, sem categoria; o
    importado volta com a descrição do extrato, e o lançado à mão fica com a descrição que tem.
    Nenhum lado é apagado. Com uma das contas arquivada, ela fica só para leitura e não se desfaz;
  - um lado de transferência nunca fica excluído;
  - o resultado da importação mostra "Parecem transferências entre suas contas": cada linha
    importada com um só par possível, com "Converter". Nada é convertido sozinho;
  - lançamento de fatura de cartão não se converte nem serve de par (Fatia 05a), nem o pagamento de fatura (Fatia 05b);
  - converter e desfazer contam como edição do importado no histórico da importação.

### 6. Importação de extratos — Fatia 04a

Ver [ADR 0006](decisoes/0006-importacao-idempotente.md) e [ADR 0014](decisoes/0014-importacao-de-extratos.md).
A importação de fatura de cartão, que usa a mesma tela, está no módulo 8 (Fatia 05c).

- **Formatos:** OFX (versões 1.x em SGML e 2.x em XML) e CSV com perfil, reconhecidos pelo
  conteúdo, não pela extensão. O arquivo pode ter no máximo 5 MB e 3.000 movimentações.
  - Charset: o BOM decide; sem ele, UTF-8 e, se não for UTF-8 válido, windows-1252.
  - Data do OFX: o dia do `DTPOSTED`, sem converter fuso. O valor aceita ponto ou vírgula decimal.
  - Descrição: o `MEMO`, senão o `NAME`, senão "Sem descrição", cortada em 255 caracteres. A
    descrição original do banco fica guardada.
  - Extrato de mais de uma conta é recusado. A fatura de cartão (OFX de cartão ou o CSV da fatura
    do Nubank) numa conta também: "Este arquivo é a fatura de um cartão: escolha um cartão no lugar
    da conta."; ela entra num cartão (módulo 8).
- **Conta:** escolhida à mão, antes do arquivo, no campo "Importar em", que desde a 05c lista as
  contas e os cartões ativos; vem preenchida pelo atalho ou pelo último lugar usado na sessão. Se o
  mesmo extrato OFX já foi importado em outra conta ativa, a revisão avisa e
  oferece trocar. Do OFX fica só um hash protegido por um segredo do servidor e os 4 últimos dígitos da conta,
  nunca o número.
- **Perfil de CSV**, salvo por conta (e, desde a 05c, por cartão), criado na primeira importação de CSV dela e editável na
  revisão. Informa:
  - o separador de colunas (vírgula, ponto e vírgula ou tabulação);
  - quantas linhas de cabeçalho pular;
  - a coluna de data e o formato da data (DD/MM/AAAA, DD/MM/AA ou AAAA-MM-DD);
  - a coluna de descrição e a de valor;
  - o separador decimal;
  - se as saídas vêm negativas ou numa coluna separada;
  - a coluna do identificador do banco, opcional.

  O modelo pronto "Nubank (conta)" (`Data,Valor,Identificador,Descrição`) é sugerido quando o
  cabeçalho do arquivo bate. Nas importações seguintes da conta, o perfil aparece resumido, com
  "Editar perfil", antes da revisão.
- O fluxo tem duas etapas: **envio → revisão → confirmação**. Nada é gravado antes da confirmação,
  e nada da revisão fica guardado: na confirmação, o arquivo é enviado de novo e classificado outra
  vez.
- A revisão classifica cada linha, nesta ordem:
  - **fica de fora:** linha ilegível, valor zero, linha de saldo ("SALDO ANTERIOR") ou data além de
    12 meses depois de hoje;
  - **já importada:** a chave já existe (inclusive num lançamento excluído). É descartada;
  - **anterior ao saldo inicial da conta:** é descartada;
  - **provável duplicada:** mesma data e valor de um lançamento existente, com a mesma descrição, ou
    de qualquer descrição se ele foi lançado à mão. Vem desmarcada e diz com qual se parece. Desde a
    07c, também a nova parecida com uma ocorrência de recorrência confirmada à mão (o lançamento à
    mão ligado a ela), com até 3 dias e até 10% do valor dele (50% quando a recorrência varia):
    "Parece Aluguel Fictício de novembro, confirmado à mão em 01/11.";
  - **nova.** Vem marcada, menos a de data futura (um agendamento do banco pode não acontecer).

  Cada linha para importar já vem com a categoria e a descrição legível da primeira regra de
  categorização que casar (módulo 7). Sem regra, a categoria é escolhida à mão, com a opção de usar
  a mesma nas outras linhas de mesma descrição; a escolha à mão vale sobre a da regra. O usuário pode
  desmarcar linhas antes de confirmar. A revisão conta as marcadas, sem somar valores.

  **Ligação às recorrências (Fatia 07c)**, ver [ADR 0024](decisoes/0024-ligacao-da-importacao-com-as-recorrencias.md):
  a linha para importar liga a uma ocorrência prevista ou atrasada da mesma conta, do mesmo tipo,
  com até 3 dias e até 10% do previsto (50% quando varia), uma a uma (menos dias, depois menos
  diferença de valor), no seletor "Ligar a", com "Não ligar"; só a linha que vem marcada vem
  ligada, e desmarcar solta a ligação. A linha ligada ganha a descrição da recorrência (a do
  extrato fica guardada) e a categoria dela, menos quando a categoria foi escolhida à mão; a regra
  vem depois. Na confirmação, a ocorrência vira efetivada, ligada ao importado, com a data e o
  valor do banco, e a ligação que não serve mais não é gravada; o resultado diz "3 previstos
  confirmados pela importação".
- Os limites de lançamentos (1.000 por mês e 100.000 no total) valem na confirmação, para todas as
  linhas marcadas: ou entram todas, ou nenhuma.
- Reimportar o mesmo arquivo, ou um arquivo com período sobreposto, não duplica lançamentos. Um
  identificador do banco que mudou (o mesmo número com outra data ou outro valor) não é confiável:
  a linha vira nova ou provável duplicada, e nunca some.
- O arquivo enviado não é guardado. Fica só um registro da importação: data, conta, nome do
  arquivo, hash, período e quantidades. Se o mesmo arquivo for enviado de novo, a revisão avisa
  quando e em que conta ele foi importado, e deixa seguir.
- O histórico das importações fica na tela de Importação, a mais recente primeiro.
- Num lançamento importado o usuário pode editar categoria, descrição e observação. Tipo, data,
  valor e conta não mudam, porque vêm do banco.
- Excluir um lançamento importado só o marca como **ignorado**, e ele perde a categoria. Assim ele
  não volta numa reimportação. O ignorado fica fora da lista, do saldo e dos totais, não conta
  como uso da conta e conta nos limites. Ele pode ser restaurado: pelo "Desfazer" logo depois de
  excluir (volta com a categoria) ou na lista de excluídos da importação (volta sem categoria).
- **Desfazer importação** apaga todos os lançamentos daquela importação, inclusive os editados e os
  ignorados, depois de uma confirmação que diz quantos são. Com a conta arquivada, é recusado. O
  registro fica no histórico como desfeito. Se um lançamento dela está numa transferência convertida
  (módulo 5), a conversão é desfeita junto, e a confirmação diz o que acontece com o outro lado, que
  volta a ser receita ou despesa, sem categoria; com o outro lado numa conta arquivada, o desfazer é
  recusado. Se uma despesa dela virou pagamento de fatura (módulo 8), o pagamento sai junto, e a fatura volta a ter o
  pendente; a confirmação avisa ("O pagamento de 09/11 sai, e a fatura de outubro de Cartão Horizonte volta a ter esse
  valor pendente."). Com o cartão dele arquivado, o desfazer é recusado, e a tela avisa antes da confirmação. Desde a
  07c, as ocorrências confirmadas pela importação voltam a ser previstas (ou atrasadas).
- O registro da importação e o perfil de CSV não impedem excluir a conta: saem junto com ela, como
  os importados ignorados.
- **Transferência entre contas próprias** aparece nos dois extratos e entra como despesa numa conta
  e receita na outra. O lançamento importado pode ser convertido em transferência, ligado ao da outra
  conta, com o mesmo valor e o sinal oposto (módulo 5).
- A importação de fatura de cartão está no módulo 8 (Fatia 05c).

### 7. Regras de categorização — Fatias 04b e 05c

Ver [ADR 0015](decisoes/0015-regras-de-categorizacao.md) e
[ADR 0019](decisoes/0019-importacao-de-fatura-e-regras-com-cartao.md).

- **Condição:** **contém**, **começa com** ou **igual a**, aplicada à descrição do extrato no
  lançamento importado e à descrição no lançamento manual. A comparação ignora maiúsculas, acentos,
  espaços repetidos e pontuação: "UBER *TRIP" e "UBER* TRIP" são o mesmo texto, e "pag uber" casa com
  "PAG*UBERTRIP 8812". O texto tem até 255 caracteres e ao menos 2 letras ou números.
- **Categoria:** obrigatória e ativa. A natureza dela define o tipo: uma regra com categoria de
  despesa só pega despesas, e uma de receita, só receitas.
- **Conta ou cartão:** todas as contas e cartões, uma conta ativa ou, desde a 05c, um cartão ativo;
  nunca uma conta e um cartão juntos. A regra de todas vale também nas compras e nos estornos dos
  cartões; a de um cartão, só nos dele. O pagamento de fatura nunca entra: não é receita nem despesa.
- **Descrição legível**, opcional: troca a descrição do lançamento importado ("PAG*UBERTRIP 8812" →
  "Uber"); a do extrato continua guardada. No lançamento manual, a regra só põe a categoria.
- **Ordem:** a lista é numerada, e vale a primeira regra que casar. A regra nova entra em 1º lugar;
  "Subir" e "Descer" mudam a posição.
- Cada usuário pode ter até 200 regras. A mesma condição (mesmo texto, condição, natureza, conta e
  cartão) não se repete.
- O diálogo da regra mostra, enquanto ela é escrita, com quantos lançamentos ela casa, quantos deles
  estão sem categoria e até 3 exemplos.
- **Onde as regras agem:**
  - na revisão da importação, de extrato ou de fatura, cada linha para importar vem com a categoria e a descrição da primeira
    regra que casar, marcada "pela 2ª regra". Trocar a categoria no seletor vale e não volta, e a
    confirmação grava o que a revisão mostrou;
  - em "Aplicar regras": na tela de Regras, no aviso que aparece depois de criar uma regra e em
    Lançamentos com o filtro "Sem categoria". Valem as receitas e despesas sem categoria, manuais e
    importadas, de contas ativas e de qualquer data, e também as compras e os estornos sem categoria
    de cartões ativos: a regra categoriza a compra inteira, com todas as parcelas, inclusive na
    fatura paga; cada compra conta uma vez, e o exemplo dela mostra o cartão, a data da compra e o
    valor total. Uma prévia agrupada por regra diz quantos lançamentos e compras cada uma pega;
    desmarcar uma regra deixa os lançamentos dela sem categoria.
- Uma regra nunca troca a categoria que um lançamento já tem, posta à mão ou por outra regra. A
  descrição legível só troca a do importado que ainda está igual à do extrato.
- **Sugestão de regra:** no resultado da importação, as descrições que ganharam categoria à mão na
  revisão (até 5) aparecem com "Criar regra"; ao salvar um importado que estava sem categoria e
  ganhou uma, o aviso oferece "Criar regra". O texto vem preenchido com a descrição do extrato até o
  primeiro trecho com número ("PAG*UBERTRIP 8812" → "PAG*UBERTRIP"), e tudo pode ser editado antes de
  salvar. Não há sugestão quando uma regra ativa já casa com a descrição.
- **Categoria, conta e cartão da regra:** a regra é uso da categoria; com regras, a categoria não se
  exclui, só se arquiva. Uma regra com a categoria, a conta ou o cartão arquivado fica pausada até a
  reativação. Excluir a conta exclui as regras só dela; excluir o cartão, as só dele.
- Excluir uma regra não muda os lançamentos que ela já categorizou.

### 8. Cartões de crédito — Fatias 05a, 05b e 05c

Ver [ADR 0017](decisoes/0017-cartao-de-credito-faturas-e-parcelas.md), que substitui o
[ADR 0005](decisoes/0005-cartao-fatura-parcelas.md).

**Fatia 05a: cartões, faturas, compras e estornos.**

- **Cartão:**
  - campos: nome (até 60 caracteres), limite, dia de fechamento, dia de vencimento, conta de
    pagamento e cor (opcional, a paleta das contas). Nenhum número, bandeira ou final de cartão é
    pedido ou guardado;
  - nome: único entre os cartões ativos, com a mesma comparação dos nomes de conta;
  - limite: obrigatório, maior que zero, com até 2 casas decimais e até 13 dígitos antes da vírgula.
    Uma compra nunca é recusada por passar dele: o banco já aprovou;
  - dias de 1 a 31. Se o vencimento é maior que o fechamento, a fatura vence no mesmo mês em que
    fecha; senão, no mês seguinte. Com o vencimento no mesmo mês, o fechamento vai até o dia 27, porque
    em fevereiro os dias 28 a 31 empatariam com o vencimento: "fecha 28 e vence 30" é recusado, e
    "fecha 25 e vence 5" e "fecha 31 e vence 31" valem;
  - conta de pagamento: obrigatória, uma conta ativa corrente, poupança ou carteira. Ao editar o
    cartão, a conta que ele já tem pode ficar, mesmo arquivada, e a tela de Cartões avisa "Conta de
    pagamento arquivada";
  - até 20 cartões por usuário, contando os arquivados, em ordem alfabética.
- **Mudar os dias** vale da fatura seguinte à aberta em diante, como nos bancos: a aberta e as
  anteriores ficam como estão; as futuras já gravadas são recalculadas (perdem um ajuste), e as compras
  delas mudam de fatura quando for o caso. Na primeira fatura com os dias novos, o fechamento nunca fica
  antes do dia seguinte ao fechamento da aberta. O diálogo avisa a partir de qual fatura os dias novos
  valem. A exceção é o cartão vazio, sem nenhuma compra ou estorno lançado, sem ajuste de fechamento e, desde a 05b,
  sem pagamento e sem fatura marcada como paga fora do Flux e, desde a 05c, sem importação de fatura (nem a desfeita),
  como o cartão novo ou aquele cujas compras foram todas
  excluídas: nele, os dias novos valem já,
  inclusive na fatura aberta, as faturas vazias que restaram são apagadas, e o diálogo avisa "O cartão
  ainda não tem lançamentos: os dias novos valem já.".
- **Arquivar, reativar e excluir:**
  - arquivar sempre pode. Com lançamentos em faturas abertas e futuras, a confirmação diz quanto; sem
    eles, arquiva direto e oferece "Desfazer";
  - arquivado, o cartão sai dos seletores, e as compras, os estornos, as faturas e os ajustes dele
    ficam só para leitura até ele ser reativado;
  - reativar é recusado se já houver um cartão ativo com o mesmo nome. Cartão arquivado não se edita;
  - excluir só é permitido sem compras, sem estornos e, desde a 05b, sem pagamentos; com eles, o sistema diz quantos
    são ("tem 12 compras, 1 estorno e 2 pagamentos") e oferece arquivar. As faturas vazias saem junto e, desde a 05c,
    o registro das importações de fatura, o perfil de CSV e as regras do cartão.
- **Fatura:**
  - existe uma por cartão por mês de referência, que é o mês do vencimento ("fatura de dezembro"
    vence em dezembro);
  - quando o dia de fechamento ou de vencimento não existe no mês (31 em fevereiro), vale o último dia
    do mês;
  - a compra feita até o fechamento, inclusive, entra na fatura que fecha naquele mês; depois dele, na
    seguinte. Com fechamento no dia 3 e vencimento no dia 10, a compra de 03/11 entra na fatura de
    novembro (fecha 03/11, vence 10/11), e a de 04/11, na de dezembro;
  - é gravada, com as datas do momento, quando a primeira compra ou estorno cai nela, quando o
    fechamento dela é ajustado ou quando a troca de dias precisa guardar as datas antigas. Não é
    apagada sozinha e sai com o cartão; a exceção é a troca de dias do cartão vazio, que apaga as faturas
    sem nada dentro. Até ser gravada, a fatura mostra as datas pelos dias do cartão;
  - a situação é calculada: futura (o período ainda não começou), aberta (hoje está no período) ou
    fechada (já passou do fechamento). Na 05b, paga (abaixo);
  - totais: compras, estornos e total = compras − estornos. Com mais estorno que compra, o total
    aparece como "Crédito de R$ 30,00". "Depois desta" soma as faturas seguintes, também como crédito
    quando é o caso. Os meses levam o ano quando a fatura não é do ano corrente ou quando o intervalo
    passa de um ano para o outro;
  - o endereço é /cartoes/2/faturas/2026-12. As setas andam de mês em mês, da fatura mais antiga com
    lançamento até a mais distante entre a última com parcela e 12 meses depois da aberta. Um mês sem
    lançamento mostra as datas, o estado vazio e "Nova compra".
- **Ajuste de fechamento:** vale só para aquela fatura. A data nova fica entre o dia seguinte ao
  fechamento da anterior e a véspera do vencimento dela e do fechamento da seguinte. A fatura seguinte
  começa no dia seguinte ao fechamento ajustado. Compras e estornos com data no trecho que mudou trocam
  de fatura, com todas as parcelas, e o aviso diz quantos de cada mudaram ("Fechamento ajustado. 2
  compras e 1 estorno mudaram de fatura."). "Voltar ao fechamento normal" desfaz, com o fechamento
  pelos dias que valiam para aquela fatura: depois de uma troca de dias, a aberta e as anteriores voltam
  aos dias de antes. Cartão arquivado não ajusta.
- **Compra:**
  - campos: cartão ativo, data, descrição (até 255 caracteres), valor total, parcelas de 1 a 48 (1 é
    à vista), categoria de despesa (opcional) e observação (opcional, até 1.000 caracteres). A
    categoria arquivada que a compra já tem continua com ela;
  - data de 10 anos antes de hoje até 12 meses depois de hoje; as duas pontas valem ("A data precisa ser
    12/11/2016 ou depois."). A faixa vale para a data que se lança: a compra que passou de 10 anos ainda se
    edita com a data que tem. A compra no passado cai na fatura daquela data, mesmo fechada, pelos dias que
    o cartão tinha na época;
  - cada parcela vale o total dividido por N, truncado no centavo, e o resto vai para a 1ª: R$ 100,00
    em 3x dá 33,34 + 33,33 + 33,33. O mínimo é 1 centavo por parcela ("Em 48x, o valor precisa ser de
    pelo menos R$ 0,48.");
  - a parcela 1 entra na fatura da compra, e a parcela k, k−1 faturas depois. As parcelas podem passar
    dos 12 meses;
  - **compra em andamento:** "Começa na parcela" (a 5ª de 10) cria só as parcelas 5 a 10, nas faturas
    certas pela data da compra e com os valores da divisão do total. Serve para quem começa a usar o
    Flux com parcelamentos correndo;
  - o diálogo mostra a prévia das parcelas, calculada pelo servidor;
  - editar pode mudar tudo. Mudar o cartão, a data, o valor, as parcelas ou a primeira parcela regrava
    as parcelas; descrição, categoria e observação só atualizam as que existem. Excluir pede
    confirmação e diz de quais faturas as parcelas saem.
- **Estorno:** uma receita positiva na fatura da data dele, solta (não ligada a uma compra), com
  categoria de receita opcional e a mesma faixa de datas da compra. Abate o total da fatura, e o diálogo
  diz em qual fatura ele cai. Para a devolução da compra inteira antes de pagar, o certo é excluir a compra.
- **Limites:** cada parcela e cada estorno é um lançamento. Conta 1 no total e 1 no mês do vencimento
  da fatura dele ("Esta compra passaria do limite de 1.000 lançamentos em março de 2027.").
- **Em Lançamentos:**
  - uma linha por parcela e por estorno, na data do vencimento da fatura, com o cartão, a data da
    compra e a parcela ("1/3");
  - o filtro de conta vira "Conta ou cartão", nunca os dois juntos. Com um cartão, a lista do mês é a
    fatura daquele mês, com a faixa "Fatura de dezembro · fecha 03/12 · vence 10/12 · R$ 1.113,69 · Ver
    fatura" e sem o saldo do dia;
  - entradas e saídas contam as parcelas e os estornos. O saldo das contas não muda com a compra;
  - abrir uma parcela ou um estorno abre o diálogo da compra (ou do estorno).
- **Início:** desde a 06a, o card "Próximas faturas" mostra, de cada cartão ativo, as faturas fechadas com pendente (a
  vencida com "venceu em 05/11" em laranja) e a aberta, quando tem lançamento, na ordem do vencimento; a fechada mostra o
  pendente, e a aberta, o total até agora e o disponível do cartão. A futura e a paga ficam fora; sem nada a pagar,
  "Nenhuma fatura a pagar."; clicar abre a fatura. "Últimos lançamentos" fica só com os lançamentos de conta (o pagamento
  de fatura entra: é da conta).
- **Usos:** a parcela é uso da categoria, como o lançamento. A conta de pagamento é uso da conta. A
  compra e o estorno são uso do cartão ("Este cartão não pode ser excluído porque tem 12 compras e 1
  estorno.").
- A conversão em transferência só vê lançamentos de conta. As regras de categorização olham as
  compras e os estornos desde a 05c (módulo 7).

**Fatia 05b: pagamento da fatura e limite disponível** ([ADR 0018](decisoes/0018-pagamento-da-fatura-e-limite-disponivel.md)).

- **Pagamento:** "Pagar fatura", na página da fatura, grava um lançamento na conta, ligado à fatura:
  - conta: a de pagamento do cartão vem preenchida, se estiver ativa; qualquer conta ativa corrente, poupança ou carteira
    serve;
  - data: do saldo inicial da conta até hoje ("A data pode ir até hoje, 12/11/2026."); vem hoje;
  - valor: vem o pendente; parcial pode, e maior que o pendente também ("Pago a mais");
  - observação, opcional.

  Recebem pagamento a fatura aberta (pagamento antecipado) e as que já fecharam; a futura, não. O cartão arquivado não
  recebe pagamento. O pagamento fica fora de receitas e despesas, porque a despesa já foi contada na compra, entra no
  saldo da conta e conta 1 nos limites de lançamentos. O aviso diz "Pagamento registrado. A fatura de novembro está
  paga." quando ela fica paga.
- **Pago, pendente e pago a mais:** pago é a soma dos pagamentos da fatura; pendente = total − pago, nunca negativo;
  com mais pagamento que total, a fatura mostra "Pago a mais: R$ 50,00." e pergunta se falta lançar alguma compra.
- **Situação paga:** a fatura fechada com pagamento que cobre o total, ou marcada como paga fora do Flux. A fechada sem
  pagamento, vazia ou só com crédito, continua "Fechada". A aberta com pagamento antecipado continua "Aberta", com "R$
  300,00 pagos". A fechada com pendente e o vencimento passado mostra "venceu em 10/11" em laranja. Não há cálculo de
  juros.
- **Trava da fatura paga:** a compra ou o estorno com alguma parcela numa fatura paga só muda descrição, categoria e
  observação, e não se exclui ("A parcela 1/3 está na fatura de novembro, que já foi paga: só a descrição, a categoria e
  a observação mudam."). A fatura paga não se ajusta, e o ajuste de outra fatura não move compra de ou para uma fatura
  paga ("O ajuste moveria Sapataria Passo Firme, que tem parcela na fatura de novembro, já paga.").
- **Compra nova numa fatura paga:** entra. Quando o total novo passa do pago, a fatura volta a ter pendente, e a trava
  sai. Quando o pago ainda cobre o total novo (o pago a mais), ou a fatura está marcada como paga fora do Flux (a marca
  vale para a fatura inteira), ela continua paga, e a compra nova já entra travada. A prévia avisa antes de lançar ("A
  compra vai para a fatura de setembro, que já foi paga fora do Flux: ela entra travada, e só a descrição, a categoria e
  a observação vão mudar. Para corrigir um engano, desmarque a fatura."); com pagamento, o engano se corrige excluindo
  ou editando o pagamento. O mesmo vale para o estorno novo. A prévia também avisa quando o lançamento deixa a fatura
  paga: o estorno que cobre o pendente ("O estorno vai para a fatura de setembro, que fica paga com ele: ele entra
  travado, …") e a edição que diminui o valor de uma compra até o pago cobrir o total ("A compra vai ficar na fatura de
  setembro, que fica paga com ela: ela fica travada, …").
- **Edição que levaria a compra para uma fatura paga:** é recusada. Mudar a data, o cartão, o valor, as parcelas ou a
  primeira parcela de uma compra ou de um estorno que não estão numa fatura paga não pode pôr nenhuma parcela numa
  fatura paga ou marcada como paga fora do Flux ("A edição levaria a compra para a fatura de agosto, que já foi paga.
  Para lançá-la nessa fatura, exclua esta compra e lance de novo."). Para lançar lá de propósito, exclui-se a compra e
  lança-se de novo, como compra nova.
- **Página da fatura:** a trilha diz o disponível ("Cartões › Cartão Horizonte · disponível R$ 732,65 de R$
  5.000,00"). Com pendente, "Pagar fatura" e "Marcar como paga fora do Flux" ficam no topo. Os totais continuam num card,
  e o pagamento fica em outro, com o pago, o pendente e o limite disponível; o card "Pagamentos" ("Saem da conta; não são
  despesa.") lista cada pagamento. Na fatura paga, a lista diz "Paga: só descrição, categoria e observação mudam.", e os
  campos travados da compra mostram um cadeado.
- **Editar e excluir o pagamento:** pelo diálogo dele, aberto na fatura ou em Lançamentos. O lançado à mão muda conta,
  data, valor e observação e se exclui, com confirmação; a fatura volta a ter o pendente. Com a conta ou o cartão
  arquivado, fica só para leitura.
- **Paga fora do Flux:** numa fatura fechada com pendente, "Marcar como paga fora do Flux" zera o pendente sem
  lançamento (para faturas pagas antes de o usuário começar no Flux, que as contas não aceitam pelo saldo inicial).
  "Desmarcar" desfaz.
- **Converter em pagamento de fatura:** o importado "PAG FATURA" da conta, que contaria o cartão em dobro, vira o
  pagamento:
  - vale para a despesa importada, não excluída, fora de transferência, numa conta ativa corrente, poupança ou carteira,
    com data até hoje;
  - o diálogo mostra cada cartão ativo e as faturas que já fecharam ou estão abertas perto da data dela; vêm primeiro as
    fechadas com o pendente igual ao valor e o vencimento a até 5 dias da data;
  - ela perde a categoria; data, valor, conta, descrição e a identificação do extrato ficam, e reimportar o extrato
    continua dando "já importada";
  - no convertido só muda a observação; ele não se exclui: "Desfazer" o volta a despesa sem categoria.
- **Em Lançamentos:** o pagamento é uma linha da conta, "Pagamento da fatura de novembro", com o cartão e a conta (no
  celular, só a conta), o "−" em cor neutra, fora das entradas e saídas e de qualquer filtro de categoria; entra no saldo do dia com o filtro da
  conta. O filtro de tipo ganha "Pagamentos de fatura". Com o filtro de um cartão, a lista continua sendo a fatura.
- **Limite disponível** = limite − o pendente de todas as faturas, inclusive as futuras. Aparece no card de Cartões, com
  a barra e "de R$ 5.000,00 · R$ 4.267,35 em faturas a pagar", na fatura, no Início e na prévia da compra nova
  ("Disponível depois desta compra: R$ 632,65"). Negativo, aparece "Acima do limite em R$ 120,00", em vermelho. Não
  bloqueia nada.
- **Usos:** o pagamento é uso da conta (conta como lançamento) e do cartão. A fatura com pagamento ou marcada como paga
  fora do Flux tira o cartão da exceção "os dias novos valem já" da troca de dias.

**Fatia 05c: importação de fatura e regras com cartão**
([ADR 0019](decisoes/0019-importacao-de-fatura-e-regras-com-cartao.md)).

- **Onde e formatos:** "Importar em" oferece contas e cartões ativos; o atalho do cartão abre a fatura. Aceita OFX de
  cartão, CSV da fatura Nubank e CSV com perfil do cartão, com os limites da importação de extrato. No Nubank, compras
  positivas viram despesas e créditos viram estornos; extrato e fatura no destino errado são recusados.
- **Fatura:** a compra válida mais recente sugere a fatura; são oferecidas a anterior, a sugerida e a seguinte. Todas as
  linhas entram na fatura escolhida, e pagamento, saldo, total, zero, linha ilegível e data fora da faixa ficam de fora.
- **Parcelas:** "Parcela 3/10" cria a compra e as parcelas 3 a 10. A mesma compra tem loja, data e número de parcelas
  iguais; os centavos podem variar até N − 1. Uma parcela já importada com valor diferente recebe o valor do banco, salvo
  se a fatura dela estiver paga.
- **Compra e histórico:** compra importada só altera descrição, categoria e observação; excluir apaga de verdade as
  parcelas e reimportar a traz de volta. Desfazer apaga compras e parcelas, mas é recusado com cartão arquivado ou
  parcela em fatura paga. Desde a 07c, a compra à vista importada liga à prevista do cartão, com as regras da
  importação de extrato (módulo 6); a ligação fica na compra. A compra à vista parecida com uma compra à mão que
  confirmou uma ocorrência (até 3 dias e 10% do valor dela, 50% quando a recorrência varia) vem como provável
  duplicada, desmarcada.
- **Regras:** uma regra filtra todas as contas e cartões, uma conta ou um cartão. Compras e estornos de cartão contam uma
  vez, com data da compra e valor total, e a categoria alcança todas as parcelas.

### 9. Dashboard e relatórios — Fatias 06a e 06b

Ver [ADR 0020](decisoes/0020-graficos-sem-biblioteca-e-modulo-de-relatorios.md).

**Fatia 06a: relatórios e o Início.**

- **Relatórios:** página no menu, com o mês na URL; vai do primeiro dado ao mês atual e um mês fora dessa faixa abre o atual.
- **Saldo total:** o atual é o do Início; no passado, o do último dia. A conta entra do saldo inicial até a véspera do
  arquivamento no fuso de São Paulo; investimento entra e, antes do primeiro saldo inicial, aparece “—”. O card leva a Contas.
- **Receitas e despesas:** só lançamentos de receita e despesa, inclusive parcelas no vencimento e estornos como receita;
  transferências e pagamentos de fatura ficam fora. Resultado é receitas menos despesas e os cards levam à lista filtrada.
- **Média e comparação:** até três meses anteriores, com meses sem gasto valendo zero; média em centavos e percentual inteiro
  com HALF_UP, mostrado como acima, abaixo, igual ou novo.
- **Gastos por categoria:** despesas principais, subcategorias e “Direto em”; inclui Sem categoria e arquivadas, ordena por
  gasto, média e nome, mostra barra, média, comparação e links para a lista.
- **Gráficos:** receitas × despesas e saldo dos últimos até 12 meses, com balão, teclado, leitor de tela e alternativa de
  tabela. Os gráficos são desenhados pelo próprio Flux, sem biblioteca.
- **Estados:** sem conta orienta a cadastrar; antes do primeiro saldo inicial, o saldo não é inventado.
- **Início:** “Ver relatório” fica ao lado de “Ver lançamentos”. “Próximas faturas” lista, por vencimento, fechadas com
  pendente e abertas com lançamento; vencida fica laranja, a aberta mostra total e disponível, e clicar abre a fatura.
  Desde a 07b, um aviso diz quando uma conta do padrão da projeção pode ficar no negativo até o fim do mês seguinte, com
  “Ver projeção”.

**Fatia 06b:** exportar meus dados (módulo 1).

### 10. Recorrências — Fatia 07a

Ver [ADR 0022](decisoes/0022-recorrencias-calculadas.md).

- Uma recorrência tem descrição, valor, tipo, categoria opcional, uma conta ou cartão,
  frequência, início e fim opcional. São no máximo 200 por usuário, inclusive as encerradas.
- A mensal usa o dia escolhido; a semanal, o dia da semana do início; a anual, o dia e mês
  do início. O dia 31 cai no último dia do mês curto e 29/02 cai em 28/02 nos anos sem esse dia.
- O período é a chave: mês, semana de segunda a domingo ou ano. Só existe uma ocorrência
  tratada por recorrência e período, sempre a partir do maior entre início e cadastro.
- As ocorrências são calculadas: previstas até 12 meses à frente e atrasadas por até 60 dias.
  Aparecem em Recorrências, Lançamentos e no card "A confirmar" do Início, sem alterar saldo,
  relatórios, exportação de lançamentos ou limites antes da confirmação.
- Confirmar cria um lançamento na conta ou uma compra à vista no cartão. "Já lancei" sugere
  o lançamento compatível em até 3 dias e 10% do valor (50% quando varia), e também deixa
  escolher um da lista de até 10 dias. A ocorrência pode ser pulada e voltar a ser prevista.
- Excluir o lançamento confirmado, ignorar o importado ligado ou desfazer a importação devolve
  a ocorrência. Editar muda as próximas; encerrar tira só as previstas depois de hoje; retomar
  começa dali; excluir apaga o histórico da recorrência, sem apagar os lançamentos ou compras.
- Conta, cartão ou categoria arquivados pausam a recorrência. Excluir a conta ou o cartão leva
  suas recorrências junto; uma recorrência é uso da categoria.
- Para valores variáveis, como conta de luz, o previsto é uma estimativa e a confirmação usa o
  valor real. Desde a 07c, a revisão da importação liga a linha compatível à ocorrência e a confirma (módulo 6).

### 11. Orçamento — Fatia 07d

Ver [ADR 0025](decisoes/0025-orcamento.md).

- Limite mensal por categoria de despesa, na principal ou, se a pessoa quiser, também na subcategoria. A principal soma
  as subcategorias e o lançado direto nela; o total orçado não conta duas vezes a subcategoria cuja principal tem limite.
- O gasto é o de Relatórios: as despesas do mês, com a parcela no mês do vencimento e os lançamentos de data futura do
  mês. O previsto das recorrências do mês aparece à parte, listrado na barra, e o do cartão conta no mês da fatura.
- Progresso = gasto ÷ limite, com 1 casa; a cor segue o percentual mostrado (laranja de 80% em diante, vermelho de 100%
  em diante) e o texto diz "Perto do limite", "No limite" (100,0% sem passar) ou "Passou R$ x" (passou dele). Embaixo,
  "Fora do orçamento" mostra o gasto sem limite.
- Um mês por vez, do primeiro com dados ou com orçamento até 12 meses à frente; o atual e os futuros se editam, os
  passados só se leem. O mês sem orçamento oferece copiar o do mês anterior com orçamento, sem as categorias arquivadas.
- O Início mostra a linha do orçamento no card do mês. No MVP, o que sobra num mês não passa para o seguinte.

### 12. Projeção de saldo — Fatia 07b

Ver [ADR 0023](decisoes/0023-projecao-de-saldo.md).

- A página Projeção é só de leitura e calcula tudo a cada pedido.
- O período e as contas ficam no endereço: por padrão, vai até o fim do mês seguinte com as contas ativas sem
  investimento; há atalhos de 3, 6 e 12 meses e uma data de amanhã até hoje + 12 meses. Conta arquivada nunca entra.
- O saldo projetado soma o saldo de hoje, os lançamentos futuros, as recorrências previstas e as faturas na conta de
  pagamento, no vencimento. A prevista do cartão entra na fatura da data dela; pago a mais e fatura paga fora do Flux
  absorvem a prevista.
- As pendências contam hoje: a fatura vencida com pendente, a recorrência atrasada e a prevista de hoje.
- Conta de pagamento fora da seleção ou arquivada, cartão arquivado e transferência com a outra conta fora têm o
  tratamento próprio do cálculo.
- A página mostra saldo hoje, menor saldo e o dia, fim, gráfico em degraus, pendências, dia a dia e “Por conta”.
- O Início avisa quando uma conta do padrão pode ficar no negativo.

### 13. Demonstração — Fatias 08a e 08b

Ver [ADR 0026](decisoes/0026-demonstracao-com-usuario-temporario.md).

- Só existe na instância com `APP_DEMO=true`. Ali, o Entrar mostra "Entrar como demo", e o link `/demo` entra direto.
- Cada clique cria um usuário só daquele visitante, já com 12 meses de dados fictícios que terminam hoje: contas,
  cartões com parcelas, importações, regras, recorrências, orçamento e transferências. Os dados saem de um roteiro
  determinístico: a mesma data dá o mesmo resultado.
- Ninguém vê o que outro visitante fez. O usuário demo não tem senha nem e-mail de verdade e nunca recebe e-mail.
- A demo é apagada 24 horas depois de criada, ou antes, em "Encerrar a demonstração" (Minha conta ou o menu do
  usuário). Usar não estende o prazo.
- Limites: 3 demos por hora por IP e até 300 demos ao mesmo tempo (`APP_DEMO_TETO`).
- Um aviso fixo diz "Ambiente de demonstração — dados fictícios" e quando a demo será apagada.
- Na demo não é possível trocar a senha, trocar o e-mail nem excluir a conta (vira "Encerrar a demonstração").
  Exportar os dados não pede senha.
- A importação oferece dois extratos de exemplo, gerados para a data e para a demo.
- Criar uma conta a partir da demo encerra a demo: os dados fictícios não passam para a conta nova.

## Fora do escopo por enquanto

- Open Finance ou agregadores. A importação fica atrás de uma interface para ligar
  um deles depois.
- Investimentos com cotação, multimoeda, impostos e imposto de renda.
- Juros e rotativo do cartão.
- Finanças compartilhadas entre usuários, como as de um casal. O modelo
  multiusuário deixa essa porta aberta.
- Notificações e app nativo.
- Para depois do MVP: anexo de comprovante, metas, login em dois fatores e login
  com Google.

## Pontos em aberto

| Ponto | Decidir em |
|---|---|
| Provedor de e-mail em produção (SMTP) | Fatia 08 |
| Hospedagem e domínio | Fatia 08 |
| Desafio anti-robô (captcha) no cadastro, se aparecer abuso | Fatia 08 |
| Trechos da política de privacidade que dependem da publicação (hospedagem, envio de e-mail, cópias de segurança) | Fatia 08 |
| Servir a fonte Manrope pelo nginx, para a política deixar de citar o Google Fonts | Fatia 08 |

## Entregas

| Fatia | Conteúdo | Situação |
|---|---|---|
| 00 | Base: repositório, login, multiusuário, CI, Docker | Concluída |
| 01 | Base visual: tema escuro com dourado, componentes base, menu lateral responsivo e e2e no CI | Concluída |
| 02 | Conta de usuário: cadastro, confirmação de e-mail, esqueci a senha, perfil, exclusão da conta, termos e limite de tentativas | Concluída |
| 03a | Contas e categorias: cadastro, arquivamento, categorias padrão e telas | Concluída |
| 03b | Lançamentos manuais, transferências e saldo pelos lançamentos | Concluída |
| 04a | Importação de extratos OFX e CSV: revisão, histórico, ignorar e desfazer | Concluída |
| 04b | Regras de categorização: cadastro, sugestão na revisão da importação, "Aplicar regras" e "Criar regra" | Concluída |
| 04c | Conversão de importados em transferência: pares, lado novo, desfazer e sugestão no resultado da importação | Concluída |
| 05a | Cartões, faturas, compras parceladas, estornos e ajuste de fechamento | Concluída |
| 05b | Pagamento da fatura, situação paga, paga fora do Flux, conversão do importado em pagamento e limite disponível | Concluída |
| 05c | Importação de fatura de cartão e regras com cartão | Concluída |
| 06a | Dashboard e relatórios: página Relatórios, gráficos sem biblioteca e próximas faturas no Início | Concluída |
| 06b | Exportação dos dados (LGPD): JSON completo e CSV dos lançamentos, com a senha | Concluída |
| 07a | Recorrências: cadastro, previstos, confirmar, "Já lancei", pular, os previstos em Lançamentos e o card "A confirmar" | Concluída |
| 07b | Projeção de saldo: página Projeção, pendências de hoje, gráfico em degraus e aviso no Início | Concluída |
| 07c | Ligação das recorrências na importação: sugestão um a um na revisão do extrato e da fatura, a descrição e a categoria da recorrência, a confirmação pela importação e a provável duplicada da confirmação à mão | Concluída |
| 07d | Orçamento: limites por categoria e subcategoria, gasto igual a Relatórios, previsto à parte, copiar do mês anterior e a linha no Início | Concluída |
| 08a | Demonstração: usuário temporário, roteiro de 12 meses, limites, faixa e bloqueios | Implementada, aguardando publicação |
| 08b | Publicação: fonte local, política, Caddy, cópias, guia e README completo | — |
