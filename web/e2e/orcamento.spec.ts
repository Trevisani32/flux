import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test';

import { criarUsuarioConfirmado, ehDesktop, entrarCom, irPeloMenu, semRolagemHorizontal, type UsuarioDaJornada } from './apoio';

const MESES = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
];

function dataNoFuso(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
}

function primeiroDiaDoMesAnterior(data: string): string {
  const [ano, mes] = data.split('-').map(Number);
  return new Date(Date.UTC(ano, mes - 2, 1)).toISOString().slice(0, 10);
}

function mesSeguinte(mes: string): string {
  const [ano, numero] = mes.split('-').map(Number);
  return new Date(Date.UTC(ano, numero, 1)).toISOString().slice(0, 7);
}

function mesNaFrase(mes: string, hoje: string): string {
  const [ano, numero] = mes.split('-').map(Number);
  const nome = MESES[numero - 1];
  return ano === Number(hoje.slice(0, 4)) ? nome : `${nome} de ${ano}`;
}

interface Categoria {
  readonly id: number;
  readonly nome: string;
  readonly subcategorias: readonly Categoria[];
}

async function tokenDeAcesso(request: APIRequestContext, usuario: UsuarioDaJornada): Promise<string> {
  const sessao = await request.post('/api/auth/entrar', { data: { email: usuario.email, senha: usuario.senha } });
  expect(sessao.status()).toBe(200);
  return ((await sessao.json()) as { tokenAcesso: string }).tokenAcesso;
}

async function criarDados(request: APIRequestContext, hoje: string): Promise<UsuarioDaJornada> {
  const usuario = await criarUsuarioConfirmado(request, 'e2e-07d', 'Clara');
  const tokenAcesso = await tokenDeAcesso(request, usuario);
  const headers = { Authorization: `Bearer ${tokenAcesso}` };
  const conta = await request.post('/api/contas', {
    headers,
    data: {
      nome: 'Banco E2E',
      tipo: 'CORRENTE',
      saldoInicial: 5000,
      dataSaldoInicial: primeiroDiaDoMesAnterior(hoje),
      cor: null,
    },
  });
  expect(conta.status()).toBe(201);
  const { id: contaId } = (await conta.json()) as { id: number };
  const respostaDasCategorias = await request.get('/api/categorias', { headers });
  expect(respostaDasCategorias.status()).toBe(200);
  const categorias = (await respostaDasCategorias.json()) as { despesas: { ativas: readonly Categoria[] } };
  const alimentacao = categorias.despesas.ativas.find((categoria) => categoria.nome === 'Alimentação');
  const mercado = alimentacao?.subcategorias.find((categoria) => categoria.nome === 'Mercado');
  const delivery = alimentacao?.subcategorias.find((categoria) => categoria.nome === 'Delivery');
  const lazer = categorias.despesas.ativas.find((categoria) => categoria.nome === 'Lazer');
  expect(alimentacao).toEqual(expect.objectContaining({ nome: 'Alimentação' }));
  expect(mercado).toEqual(expect.objectContaining({ nome: 'Mercado' }));
  expect(delivery).toEqual(expect.objectContaining({ nome: 'Delivery' }));
  expect(lazer).toEqual(expect.objectContaining({ nome: 'Lazer' }));

  for (const [descricao, valor, categoriaId] of [
    ['Mercado E2E', 450, mercado?.id],
    ['Delivery E2E', 120, delivery?.id],
    ['Cinema E2E', 80, lazer?.id],
    ['Saque E2E', 30, null],
  ] as const) {
    const lancamento = await request.post('/api/lancamentos', {
      headers,
      data: { tipo: 'DESPESA', valor, data: hoje, descricao, contaId, categoriaId, observacao: null },
    });
    expect(lancamento.status()).toBe(201);
  }
  const recorrencia = await request.post('/api/recorrencias', {
    headers,
    data: {
      tipo: 'DESPESA',
      descricao: 'Academia E2E',
      valor: 99.9,
      valorVaria: false,
      categoriaId: lazer?.id,
      contaId,
      cartaoId: null,
      frequencia: 'MENSAL',
      diaDoMes: Number(hoje.slice(8, 10)),
      comecaEm: hoje,
      terminaEm: null,
    },
  });
  expect(recorrencia.status()).toBe(201);
  return usuario;
}

function linhaDoOrcamento(page: Page, nome: string): Locator {
  return page.locator('ul.orcamento__linhas > li > app-linha-do-limite > .orcamento__linha').filter({
    has: page.locator('.orcamento__nome-texto', { hasText: new RegExp(`^${nome}$`) }),
  });
}

async function dialogoSemRolagemHorizontal(page: Page): Promise<boolean> {
  return page.evaluate(() => {
    const pecas = Array.from(document.querySelectorAll('.cdk-overlay-pane, .mat-mdc-dialog-surface, .limites__tabela'));
    return pecas.length >= 3 && pecas.every((peca) => {
      const caixa = peca.getBoundingClientRect();
      return peca.scrollWidth <= peca.clientWidth && caixa.left >= 0 && caixa.right <= window.innerWidth;
    });
  });
}

test('orçamento: os limites do mês, o previsto, a linha do Início e a cópia para o mês seguinte', async ({ page, request }) => {
  const hoje = dataNoFuso();
  const mes = hoje.slice(0, 7);
  const seguinte = mesSeguinte(mes);
  const usuario = await criarDados(request, hoje);

  await entrarCom(page, usuario.email, usuario.senha);
  await irPeloMenu(page, 'Orçamento');
  await expect(page.getByRole('heading', { name: 'Orçamento', level: 1 })).toBeVisible();
  await expect(page.getByRole('heading', { name: `Sem orçamento em ${mesNaFrase(mes, hoje)}`, level: 2 })).toBeVisible();
  await expect(page.getByText('Defina os limites de gasto do mês.', { exact: true })).toBeVisible();
  await expect(page.locator('.orcamento__copiar')).toHaveCount(0);

  await page.getByRole('button', { name: 'Definir limites', exact: true }).click();
  const dialogo = page.getByRole('dialog');
  // O diálogo põe o foco no título quando termina de abrir; digitar antes disso perde o texto.
  await expect(dialogo.getByRole('heading', { name: `Limites de ${mesNaFrase(mes, hoje)}`, level: 2 })).toBeFocused();
  await expect.poll(() => dialogoSemRolagemHorizontal(page)).toBe(true);
  await dialogo.getByLabel('Limite de Alimentação', { exact: true }).fill('500,00');
  await dialogo.getByLabel('Limite de Delivery', { exact: true }).fill('100,00');
  await dialogo.getByLabel('Limite de Lazer', { exact: true }).fill('200,00');
  await dialogo.getByRole('button', { name: 'Salvar limites', exact: true }).click();
  await expect(page.getByText('Limites salvos.', { exact: true })).toBeVisible();

  const linhas = page.locator('ul.orcamento__linhas > li > app-linha-do-limite > .orcamento__linha');
  await expect(linhas.locator('.orcamento__nome-texto')).toHaveText(['Alimentação', 'Lazer']);
  const alimentacao = linhaDoOrcamento(page, 'Alimentação');
  await expect(alimentacao.locator('.orcamento__valores')).toHaveText('R$\u00a0570,00 de R$\u00a0500,00');
  await expect(alimentacao.locator('.orcamento__percentual')).toHaveText('114,0%');
  await expect(alimentacao.locator('.orcamento__texto-do-estado')).toHaveText('Passou R$\u00a070,00');
  const lazer = linhaDoOrcamento(page, 'Lazer');
  await expect(lazer.locator('.orcamento__valores')).toHaveText('R$\u00a080,00 de R$\u00a0200,00');
  await expect(lazer.locator('.orcamento__percentual')).toHaveText('40,0%');
  await expect(lazer.locator('.orcamento__texto-do-estado')).toHaveText('Sobram R$\u00a0120,00');
  await expect(lazer.locator('.orcamento__previsto')).toHaveText('+ R$\u00a099,90 previsto');
  await expect(page.locator('.orcamento__resumo .orcamento__numero')).toHaveText([
    'R$\u00a0700,00',
    'R$\u00a0650,00',
    'R$\u00a050,00',
  ]);
  if (ehDesktop(page)) {
    await expect(page.locator('.orcamento__resumo .orcamento__nota')).toHaveText([
      '3 limites',
      'nas categorias orçadas',
      '92,9% usado',
    ]);
    await expect(page.locator('.orcamento__nota-da-barra.flux-so-desktop'))
      .toHaveText('Perto do limite · com o previsto (R$\u00a099,90), passa R$\u00a049,90.');
  } else {
    await expect(page.locator('.orcamento__nota-da-barra.flux-so-celular'))
      .toHaveText('92,9% · com o previsto, passa R$\u00a049,90.');
  }
  await alimentacao.getByRole('button', { name: 'Subcategorias de Alimentação', exact: true }).click();
  const subcategorias = alimentacao.locator('+ ul.orcamento__subcategorias .orcamento__linha');
  const delivery = subcategorias.filter({ has: page.locator('.orcamento__nome-texto', { hasText: /^Delivery$/ }) });
  await expect(delivery.locator('.orcamento__valores')).toHaveText('R$\u00a0120,00 de R$\u00a0100,00');
  await expect(delivery.locator('.orcamento__texto-do-estado')).toHaveText('Passou R$\u00a020,00');
  await expect(subcategorias.filter({ has: page.locator('.orcamento__nome-texto', { hasText: /^Mercado$/ }) })
    .locator('.orcamento__sem-limite')).toHaveText('sem limite próprio');
  const fora = page.locator('app-card').filter({
    has: page.getByRole('heading', { name: 'Fora do orçamento', level: 2 }),
  });
  await expect(fora.locator('.orcamento__fora-nome')).toHaveText(['Sem categoria']);
  await expect(fora.locator('.orcamento__fora-valor')).toHaveText(['R$\u00a030,00']);
  expect(await semRolagemHorizontal(page)).toBe(true);

  await irPeloMenu(page, 'Início');
  const linhaDoInicio = ehDesktop(page)
    ? page.locator('.inicio-orcamento span.flux-so-desktop')
    : page.locator('.inicio-orcamento span.flux-so-celular');
  await expect(linhaDoInicio).toHaveText(ehDesktop(page)
    ? 'Orçamento: R$\u00a0650,00 de R$\u00a0700,00 · 1 acima'
    : 'Orçamento: 92,9% de R$\u00a0700,00 · 1 acima');
  const verOrcamento = page.getByRole('link', { name: 'Ver orçamento', exact: true });
  await expect(verOrcamento).toHaveAttribute('href', '/orcamento');
  await verOrcamento.click();
  await expect(page.getByRole('heading', { name: 'Orçamento', level: 1 })).toBeVisible();

  await page.getByRole('button', { name: 'Próximo mês', exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`[?&]mes=${seguinte}`));
  await expect(page.getByRole('heading', { name: `Sem orçamento em ${mesNaFrase(seguinte, hoje)}`, level: 2 })).toBeVisible();
  await expect(page.getByText(`Copie os limites de ${mesNaFrase(mes, hoje)} ou defina novos.`, { exact: true })).toBeVisible();
  const textoDaCopia = `Copiar de ${mesNaFrase(mes, hoje)}`;
  if (ehDesktop(page)) {
    await expect(page.locator('.orcamento__copiar .flux-so-desktop'))
      .toHaveText(`${textoDaCopia} (3 limites, R$\u00a0700,00)`);
  } else {
    const textoCurtoDaCopia = page.locator('.orcamento__copiar .flux-so-celular:not(.orcamento__nota-da-copia)');
    await expect(textoCurtoDaCopia).toHaveText(textoDaCopia);
    await expect(page.locator('.orcamento__nota-da-copia')).toHaveText('3 limites, R$\u00a0700,00');
  }
  await page.locator('.orcamento__copiar').click();
  await expect(page.getByText(
    `Orçamento de ${mesNaFrase(seguinte, hoje)} copiado de ${mesNaFrase(mes, hoje)}: 3 limites.`,
    { exact: true },
  )).toBeVisible();
  await expect(linhas.locator('.orcamento__nome-texto')).toHaveText(['Alimentação', 'Lazer']);
  const lazerDoSeguinte = linhaDoOrcamento(page, 'Lazer');
  await expect(lazerDoSeguinte.locator('.orcamento__percentual')).toHaveText('0,0%');
  await expect(lazerDoSeguinte.locator('.orcamento__texto-do-estado')).toHaveText('Sobram R$\u00a0200,00');
  await expect(lazerDoSeguinte.locator('.orcamento__previsto')).toHaveText('+ R$\u00a099,90 previsto');
  expect(await semRolagemHorizontal(page)).toBe(true);
});
