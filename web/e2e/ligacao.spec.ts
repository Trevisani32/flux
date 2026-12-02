import { expect, test, type APIRequestContext } from '@playwright/test';

import { criarUsuarioConfirmado, entrarCom, irPeloMenu, semRolagemHorizontal, type UsuarioDaJornada } from './apoio';

function hojeNoFuso(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
}

function primeiroDiaDoMesAnterior(data: string): string {
  const [ano, mes] = data.split('-').map(Number);
  return new Date(Date.UTC(ano, mes - 2, 1)).toISOString().slice(0, 10);
}

function diaEMes(data: string): string {
  return `${data.slice(8, 10)}/${data.slice(5, 7)}`;
}

function dataDaOcorrencia(data: string, hoje: string): string {
  const nomes = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'];
  const [ano, mes, dia] = data.split('-').map(Number);
  const dataCurta = data.slice(0, 4) === hoje.slice(0, 4) ? diaEMes(data) : `${diaEMes(data)}/${data.slice(0, 4)}`;
  return `${nomes[new Date(Date.UTC(ano, mes - 1, dia)).getUTCDay()]}, ${dataCurta}`;
}

function extratoDeHoje(hoje: string): Buffer {
  const data = hoje.replaceAll('-', '');
  const transacao = (fitid: string, valor: string, memo: string) =>
    `<STMTTRN><TRNTYPE>OTHER<DTPOSTED>${data}000000[-3:BRT]<TRNAMT>${valor}<FITID>${fitid}<MEMO>${memo}</STMTTRN>\n`;
  return Buffer.from('OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\nCHARSET:1252\n\n<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>BRL\n'
    + '<BANKACCTFROM><BANKID>0341<ACCTID>07070-9<ACCTTYPE>CHECKING</BANKACCTFROM>\n<BANKTRANLIST>\n'
    + transacao('e2e-07c-1', '-119.90', 'DEB AUT NETFIBRA E2E')
    + transacao('e2e-07c-2', '-12.00', 'PADARIA E2E')
    + '</BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>\n', 'utf8');
}

async function criarDados(
  request: APIRequestContext,
  hoje: string,
): Promise<{ readonly usuario: UsuarioDaJornada; readonly token: string; readonly recorrenciaId: number }> {
  const usuario = await criarUsuarioConfirmado(request, 'e2e-07c', 'Rita');
  const sessao = await request.post('/api/auth/entrar', { data: { email: usuario.email, senha: usuario.senha } });
  expect(sessao.status()).toBe(200);
  const { tokenAcesso } = (await sessao.json()) as { tokenAcesso: string };
  const headers = { Authorization: `Bearer ${tokenAcesso}` };
  const conta = await request.post('/api/contas', {
    headers,
    data: { nome: 'Banco E2E', tipo: 'CORRENTE', saldoInicial: 1000, dataSaldoInicial: primeiroDiaDoMesAnterior(hoje), cor: null },
  });
  expect(conta.status()).toBe(201);
  const { id: contaId } = (await conta.json()) as { id: number };
  const categorias = await request.get('/api/categorias', { headers });
  expect(categorias.status()).toBe(200);
  const lista = (await categorias.json()) as {
    despesas: {
      ativas: readonly {
        id: number;
        nome: string;
        subcategorias: readonly { id: number; nome: string }[];
      }[];
    };
  };
  const moradia = lista.despesas.ativas.find((principal) => principal.nome === 'Moradia');
  expect(moradia).toEqual(expect.objectContaining({ nome: 'Moradia' }));
  const categoria = moradia?.subcategorias.find((subcategoria) => subcategoria.nome === 'Contas da casa');
  expect(categoria).toEqual(expect.objectContaining({ nome: 'Contas da casa' }));
  const recorrencia = await request.post('/api/recorrencias', {
    headers,
    data: {
      tipo: 'DESPESA',
      descricao: 'Internet E2E',
      valor: 119.9,
      valorVaria: false,
      categoriaId: categoria?.id,
      contaId,
      cartaoId: null,
      frequencia: 'MENSAL',
      diaDoMes: Number(hoje.slice(8, 10)),
      comecaEm: hoje,
      terminaEm: null,
    },
  });
  expect(recorrencia.status()).toBe(201);
  const { id: recorrenciaId } = (await recorrencia.json()) as { id: number };
  return { usuario, token: tokenAcesso, recorrenciaId };
}

async function ocorrenciasAConfirmar(request: APIRequestContext, token: string): Promise<readonly { descricao: string; data: string }[]> {
  const resposta = await request.get('/api/recorrencias/a-confirmar', { headers: { Authorization: `Bearer ${token}` } });
  expect(resposta.status()).toBe(200);
  return ((await resposta.json()) as { ocorrencias: readonly { descricao: string; data: string }[] }).ocorrencias;
}

test('importação: a linha do extrato liga ao previsto, a confirmação o confirma e desfazer o devolve', async ({ page, request }) => {
  const hoje = hojeNoFuso();
  const { usuario, token, recorrenciaId } = await criarDados(request, hoje);

  await entrarCom(page, usuario.email, usuario.senha);
  await expect(page.getByRole('heading', { name: `Olá, ${usuario.nome}`, level: 1 })).toBeVisible();
  await irPeloMenu(page, 'Importação');
  await page.getByLabel('Importar em', { exact: true }).selectOption({ label: 'Banco E2E' });
  await page.locator('#importacao-arquivo').setInputFiles({
    name: 'extrato-07c.ofx',
    mimeType: 'application/x-ofx',
    buffer: extratoDeHoje(hoje),
  });
  await expect(page.getByRole('heading', { name: 'Revisar importação', level: 1 })).toBeVisible();

  const linha = page.locator('.revisao__linha').filter({ hasText: 'DEB AUT NETFIBRA E2E' });
  const seletor = page.getByLabel(`Ligar DEB AUT NETFIBRA E2E de ${diaEMes(hoje)} a`, { exact: true });
  const opcao = `Internet E2E · ${dataDaOcorrencia(hoje, hoje)} · −R$\u00a0119,90`;
  await expect(linha.locator('.revisao__descricao b')).toHaveText('Internet E2E');
  await expect(linha.locator('.revisao__banco')).toHaveText('No extrato: DEB AUT NETFIBRA E2E');
  await expect(linha.locator('.revisao__por-recorrencia')).toHaveText('pela recorrência');
  await expect(linha.getByRole('button', { name: 'Categoria de Internet E2E: Moradia › Contas da casa, pela recorrência', exact: true }))
    .toHaveText('Moradia › Contas da casa');
  await expect(seletor).toHaveValue(`${recorrenciaId}:${hoje.slice(0, 7)}-01`);
  await expect(seletor.locator('option:checked')).toHaveText(opcao);
  await expect(page.locator('.revisao__resumo'))
    .toHaveText('2 de 2 marcadas · 1 ligada a previsto. As desmarcadas, as já importadas e as de fora não entram.');

  await seletor.selectOption('');
  await expect(linha.locator('.revisao__descricao b')).toHaveText('DEB AUT NETFIBRA E2E');
  await expect(linha.locator('.revisao__por-recorrencia')).toHaveCount(0);
  await expect(linha.getByRole('button', { name: 'Categoria de DEB AUT NETFIBRA E2E: Sem categoria', exact: true }))
    .toHaveText('Sem categoria');
  await expect(page.locator('.revisao__resumo')).toHaveText('2 de 2 marcadas. As desmarcadas, as já importadas e as de fora não entram.');
  await seletor.selectOption({ label: opcao });
  await expect(linha.locator('.revisao__descricao b')).toHaveText('Internet E2E');
  expect(await semRolagemHorizontal(page)).toBe(true);

  await page.getByRole('button', { name: 'Importar 2 lançamentos', exact: true }).click();
  await expect(page.getByRole('heading', { name: '2 lançamentos importados em Banco E2E', level: 2 })).toBeVisible();
  await expect(page.locator('.importacao__previstos'))
    .toHaveText(`1 previsto confirmado pela importação: Internet E2E (${diaEMes(hoje)}).`);
  await expect(page.locator('.importacao__nota-dos-previstos')).toHaveText('Desfazer a importação devolve o previsto.');
  expect((await ocorrenciasAConfirmar(request, token)).map((ocorrencia) => ocorrencia.descricao)).not.toContain('Internet E2E');

  await page.getByRole('button', { name: 'Ações da importação extrato-07c.ofx', exact: true }).click();
  await page.getByRole('menuitem', { name: 'Desfazer importação', exact: true }).click();
  const dialogo = page.getByRole('dialog');
  await expect(dialogo.getByRole('heading', { name: 'Desfazer a importação de extrato-07c.ofx?', exact: true })).toBeVisible();
  await dialogo.getByRole('button', { name: 'Desfazer importação', exact: true }).click();
  await expect(page.locator('.importacao__item--desfeita b')).toHaveText('extrato-07c.ofx');
  expect((await ocorrenciasAConfirmar(request, token)).map((ocorrencia) => ({ descricao: ocorrencia.descricao, data: ocorrencia.data })))
    .toContainEqual({ descricao: 'Internet E2E', data: hoje });
});
