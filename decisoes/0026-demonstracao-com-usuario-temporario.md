# ADR 0026 — Demonstração com usuário temporário

- **Status:** Aceito. Complementa os ADRs 0007, 0008, 0009, 0011 e 0021.
- **Data:** 2026-12-03

## Contexto

O portfólio pede uma demonstração navegável com dados fictícios (Visão, item 2). O produto é multiusuário
(ADRs 0007 e 0009); uma conta compartilhada mostraria a um visitante o que outro fez e precisaria de
restauração. Os dados precisam fechar com as telas e terminar hoje.

## Decisão

- Um usuário temporário por visitante, marcado por `usuarios.demo_expira_em` (V13, com o CHECK do e-mail
  `demo-…@demo.invalid` e o índice parcial).
- `POST /api/auth/demo` roda numa transação: o limite por IP (3 por hora, devolvido na falha), a trava e o
  teto (`APP_DEMO_TETO`, `503` com `Retry-After`), o usuário (com as categorias padrão pelo evento), o roteiro
  puro (`RoteiroDaDemo`: a mesma data dá o mesmo resultado) gravado por SQL em lote e a sessão.
- O módulo `demo` depende de `compartilhado` e da `UsuariosDaDemo` do `acesso`, e ninguém depende dele.
- A sessão fica presa ao vencimento (token, renovação e cookie); trocar e-mail, trocar senha e excluir dão
  `422`; nenhum e-mail é enviado (o envio descarta `.invalid`); exportar sem senha só na demo; encerrar apaga
  em cascata, sem o evento da exclusão; a limpeza roda a cada 15 minutos.
- Os extratos de exemplo saem do roteiro do dia da criação; a configuração pública diz se a demo existe.
- O `POST /api/auth/demo` só aceita corpo JSON (`consumes`): com o CSRF desligado, um formulário de outro site
  recebe `415` e não troca a sessão de quem já entrou.

## Alternativas consideradas

- A conta compartilhada restaurada todo dia (o texto antigo do módulo 13).
- O cadastro com dados de exemplo (pede e-mail).
- Gravar pelos serviços dos módulos (mais lento e com as travas deles).
- Um seed fixo em arquivo (as datas envelhecem).
- Estender a demo com o uso.
- Converter a demo em conta.
- Captcha.

## Consequências

O roteiro conhece as tabelas dos outros módulos: toda tabela nova com `usuario_id`, ou coluna obrigatória nova
numa tabela que ele grava, entra nele, e o `SeedDaDemoIT` quebra até isso. Criar leva cerca de 0,3 s e 1.100
linhas, e 300 demos ativas somam cerca de 330 mil linhas. O token de acesso vale até 15 minutos depois de
encerrar, como na exclusão da conta. Os textos dizem "24 horas" mesmo com outra `APP_DEMO_DURACAO`.

`/api/demo/**` existe com a demo desligada; a limpeza roda mesmo com a demo desligada, para as demos criadas
antes de desligar vencerem no prazo: o `APP_DEMO` liga só o botão, o `/demo` e o `POST /api/auth/demo`. O IP real
atrás de outro proxy e a publicação ficam para o ADR 0027 (Fatia 08b).
