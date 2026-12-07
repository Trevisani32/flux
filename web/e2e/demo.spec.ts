import { expect, test } from '@playwright/test';

import {
  introducaoDaDica,
  motivoDaProjecao,
  motivoDoConfirmar,
  motivoDoOrcamento,
  textoDaFaixa,
  textoDaFaixaCompacta,
} from '../src/app/core/demo/textos-da-demo';
import { botaoDoUsuario, ehDesktop, irPeloMenu, semRolagemHorizontal } from './apoio';

interface SessaoDaDemo {
  readonly tokenAcesso: string;
  readonly usuario: {
    readonly demo: {
      readonly criadaEm: string;
      readonly expiraEm: string;
    };
  };
}

interface AvisoDaProjecao {
  readonly contas: readonly {
    readonly contaNome: string;
    readonly primeiroNegativo: string | null;
  }[];
}

function hojeEmSaoPaulo(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
}

function diasAntes(data: string, dias: number): string {
  const instante = new Date(`${data}T12:00:00Z`);
  instante.setUTCDate(instante.getUTCDate() - dias);
  return instante.toISOString().slice(0, 10);
}

test('demonstração: entrar como demo, a faixa, a dica, o extrato de exemplo, os bloqueios e encerrar', async ({ page }) => {
  const hoje = hojeEmSaoPaulo();
  const mes = hoje.slice(0, 7);
  const agua = diasAntes(hoje, 3);

  await page.goto('/entrar');
  const respostaDaDemo = page.waitForResponse((resposta) => resposta.request().method() === 'POST'
    && resposta.url().endsWith('/api/auth/demo'));
  await page.getByRole('button', { name: 'Entrar como demo', exact: true }).click();
  const resposta = await respostaDaDemo;
  expect(resposta.status()).toBe(200);
  const sessao = await resposta.json() as SessaoDaDemo;

  await expect(page.getByRole('heading', { name: 'Olá, Visitante', exact: true })).toBeVisible();
  const faixa = page.getByRole('region', { name: 'Aviso da demonstração', exact: true });
  await expect(faixa).toContainText(ehDesktop(page)
    ? textoDaFaixa(sessao.usuario.demo.expiraEm, new Date())
    : textoDaFaixaCompacta(sessao.usuario.demo.expiraEm));
  await page.locator('mat-sidenav-content').evaluate((elemento) => elemento.scrollTo({ top: 600 }));
  await expect.poll(() => page.locator('mat-sidenav-content').evaluate((elemento) => elemento.scrollTop)).toBeGreaterThan(100);
  await expect.poll(async () => (await faixa.boundingBox())?.y).toBe(ehDesktop(page) ? 0 : 60);

  const respostaDoAviso = await page.request.get('/api/projecao/aviso', {
    headers: { Authorization: `Bearer ${sessao.tokenAcesso}` },
  });
  expect(respostaDoAviso.ok()).toBe(true);
  const aviso = await respostaDoAviso.json() as AvisoDaProjecao;
  const dica = page.getByRole('region', { name: 'Por onde começar', exact: true });
  await expect(dica).toContainText(introducaoDaDica(sessao.usuario.demo.criadaEm));
  await expect(dica).toContainText(motivoDoOrcamento('Delivery', mes));
  await expect(dica).toContainText(motivoDoConfirmar('Conta de água Fictícia', agua));
  await expect(dica).toContainText(motivoDaProjecao(aviso.contas[0].contaNome, aviso.contas[0].primeiroNegativo));
  expect(await semRolagemHorizontal(page)).toBe(true);

  await dica.getByRole('button', { name: 'Fechar a dica' }).click();
  await expect(page.getByRole('heading', { name: 'Por onde começar', exact: true })).toHaveCount(0);
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Olá, Visitante', exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Por onde começar', exact: true })).toHaveCount(0);

  await irPeloMenu(page, 'Importação');
  await expect(page.getByText('Na demonstração, use os extratos de exemplo.', { exact: true })).toBeVisible();
  const novaImportacao = page.getByRole('heading', { name: 'Nova importação', exact: true });
  const exemplos = page.getByRole('heading', { name: 'Extratos de exemplo', exact: true });
  const caixaDaNovaImportacao = await novaImportacao.boundingBox();
  const caixaDosExemplos = await exemplos.boundingBox();
  expect(caixaDaNovaImportacao).not.toBeNull();
  expect(caixaDosExemplos).not.toBeNull();
  if (ehDesktop(page)) {
    expect(caixaDaNovaImportacao!.x).toBeLessThan(caixaDosExemplos!.x);
  } else {
    expect(caixaDosExemplos!.y).toBeLessThan(caixaDaNovaImportacao!.y);
  }
  expect(await semRolagemHorizontal(page)).toBe(true);
  await page.getByRole('button', { name: 'Usar este exemplo', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'Revisar importação', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Importar 7 lançamentos', exact: true }).click();
  await expect(page.getByRole('heading', { name: '7 lançamentos importados em Banco Aurora', level: 2 })).toBeVisible();

  await botaoDoUsuario(page, 'Visitante').click();
  await page.getByRole('menuitem', { name: 'Minha conta', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Esta demonstração', level: 2 })).toBeVisible();
  await expect(page.getByText('Bloqueado na demonstração', { exact: true })).toHaveCount(2);
  await expect(page.getByRole('button', { name: 'Excluir minha conta', exact: true })).toHaveCount(0);
  expect(await semRolagemHorizontal(page)).toBe(true);

  await botaoDoUsuario(page, 'Visitante').click();
  await page.getByRole('menuitem', { name: 'Encerrar a demonstração', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Encerrar a demonstração?', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Encerrar e apagar', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Entrar', level: 1, exact: true })).toBeVisible();
  await expect(page.getByText('Demonstração encerrada.', { exact: true })).toBeVisible();
});
