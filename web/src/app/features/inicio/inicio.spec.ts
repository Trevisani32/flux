import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { Observable, Subject, of, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { AuthService } from '../../core/auth/auth.service';
import { Usuario } from '../../core/auth/sessao';
import { AGORA } from '../../core/tempo/agora';
import { Cartao, CartoesService, ListaDeCartoes } from '../cartoes/cartoes.service';
import { PagamentoDialogo } from '../cartoes/pagamento-dialogo/pagamento-dialogo';
import { CategoriasService, ListaDeCategorias } from '../categorias/categorias.service';
import { ContasService, ListaDeContas } from '../contas/contas.service';
import { ItemDaLista, LancamentosService, ListaDoMes } from '../lancamentos/lancamentos.service';
import { AvisoDaProjecao, ProjecaoService } from '../projecao/projecao.service';
import { FluxoDaOcorrencia } from '../recorrencias/fluxo-da-ocorrencia';
import { AConfirmar, Ocorrencia, RecorrenciasService } from '../recorrencias/recorrencias.service';
import { barraDoLimite } from '../orcamento/apresentacao';
import { DEZEMBRO_VAZIO, NOVEMBRO } from '../orcamento/dados-de-teste';
import { OrcamentoDoMes, OrcamentoService } from '../orcamento/orcamento.service';
import { Inicio } from './inicio';

const comContas: ListaDeContas = {
  ativas: [
    { id: 1, nome: 'Banco Horizonte', tipo: 'CORRENTE', saldoInicial: 4218.4, dataSaldoInicial: '2026-10-01', cor: 'ROXO', saldoAtual: 4218.4, arquivadaEm: null },
    { id: 2, nome: 'Reserva de emergência', tipo: 'INVESTIMENTO', saldoInicial: 15000, dataSaldoInicial: '2026-08-15', cor: null, saldoAtual: 15000, arquivadaEm: null },
  ],
  arquivadas: [],
  totais: { geral: 19218.4, disponivel: 4218.4, investimentos: 15000 },
};

const categorias: ListaDeCategorias = { despesas: { ativas: [], arquivadas: [] }, receitas: { ativas: [], arquivadas: [] } };

const horizonte: Cartao = {
  id: 7, nome: 'Cartão Horizonte', limite: 5000, diaFechamento: 3, diaVencimento: 10, contaPagamentoId: 1, contaPagamentoNome: 'Banco Horizonte',
  contaPagamentoArquivada: false, cor: 'OURO', arquivadoEm: null,
  faturaAberta: { mes: '2026-12', inicio: '2026-11-04', fechamento: '2026-12-03', vencimento: '2026-12-10', total: 1113.69, lancamentos: 7 },
  proximaFatura: { mes: '2027-01', inicio: '2026-12-04', fechamento: '2027-01-03', vencimento: '2027-01-10', total: 631.33, lancamentos: 4 },
  emAberto: 4267.35, lancamentosEmAberto: 30, pendente: 4267.35, disponivel: 732.65, usoDoLimite: 85,
};

const comCartao: ListaDeCartoes = { ativos: [horizonte], arquivados: [] };

const padaria: ItemDaLista = {
  tipo: 'DESPESA', id: 30, data: '2026-11-06', descricao: 'Padaria Central', valor: -18.5, observacao: null, contaId: 1,
  contaNome: 'Banco Horizonte', categoriaId: null, categoriaNome: null, categoriaMaeNome: null, categoriaArquivada: false,
  contaDestinoId: null, contaDestinoNome: null, direcao: null, futuro: false, somenteLeitura: false, origem: 'MANUAL', descricaoBanco: null,
};

const novembro: ListaDoMes = {
  mes: '2026-11', hoje: '2026-11-06',
  totais: { entradas: 8491.28, quantidadeEntradas: 3, saidas: -3722.15, quantidadeSaidas: 11, resultado: 4769.13 },
  quantidadeLancamentos: 14, quantidadeTransferencias: 2, dias: [],
};

const semNada: ListaDoMes = { ...novembro, quantidadeLancamentos: 0, quantidadeTransferencias: 0,
  totais: { entradas: 0, quantidadeEntradas: 0, saidas: 0, quantidadeSaidas: 0, resultado: 0 } };

describe('Inicio', () => {
  function criar(resposta: () => Observable<ListaDeContas>, mes: ListaDoMes = novembro, ultimos: ItemDaLista[] = [padaria],
                 cartoes: () => Observable<ListaDeCartoes> = () => of(comCartao),
                 aConfirmar: () => Observable<AConfirmar> = () => of({ ate: '2026-11-13', recorrencias: 0, ocorrencias: [] }),
                 aviso: () => Observable<AvisoDaProjecao> = () => of({ contas: [] }),
                 orcamento: () => Observable<OrcamentoDoMes> = () => of(DEZEMBRO_VAZIO)) {
    const auth = { usuario: signal<Usuario | null>({ id: 1, nome: 'Dev', email: 'dev@flux.local', demo: null }) };
    const restaurado = new Subject<void>();
    const mudou = new Subject<void>();
    const lancamentos = { listar: vi.fn(() => of(mes)), ultimos: vi.fn(() => of(ultimos)), ultimaConta: null,
      restaurado$: restaurado.asObservable() };
    const fechamento = new Subject<unknown>();
    const dialogo = { open: vi.fn(() => ({ afterClosed: () => fechamento.asObservable() })) };
    TestBed.configureTestingModule({
      imports: [Inicio],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        { provide: AGORA, useValue: () => new Date('2026-11-07T02:30:00Z') },
        { provide: ContasService, useValue: { listar: resposta } },
        { provide: CartoesService, useValue: { listar: cartoes } },
        { provide: LancamentosService, useValue: lancamentos },
        { provide: RecorrenciasService, useValue: { aConfirmar } },
        { provide: ProjecaoService, useValue: { aviso } },
        { provide: OrcamentoService, useValue: { doMes: orcamento } },
        { provide: FluxoDaOcorrencia, useValue: { mudou$: mudou.asObservable() } },
        { provide: CategoriasService, useValue: { listar: () => of(categorias) } },
        { provide: MatDialog, useValue: dialogo },
      ],
    });
    const fixture = TestBed.createComponent(Inicio);
    fixture.detectChanges();
    return { elemento: fixture.nativeElement as HTMLElement, lancamentos, dialogo, fechamento, restaurado, auth, fixture };
  }

  function textos(elemento: HTMLElement, seletor: string): string[] {
    return [...elemento.querySelectorAll(seletor)].map((no) => no.textContent?.trim().replace(/\s+/g, ' ') ?? '');
  }

  it("mostra a saudação, a data e o card 'Próximas faturas' com a aberta de cada cartão (Fatia 06a)", () => {
    const cartoes = {
      ativos: [{ ...horizonte, faturasAPagar: [{ mes: '2026-11', fechamento: '2026-11-03', vencimento: '2026-11-05', pendente: 265.2 }] }],
      arquivados: [],
    };
    const { elemento } = criar(() => of(comContas), novembro, [padaria], () => of(cartoes));
    expect(elemento.querySelector('h1')?.textContent).toBe('Olá, Dev');
    expect(elemento.querySelector('p.cabecalho__subtitulo')?.textContent).toBe('Sexta-feira, 6 de novembro de 2026');
    expect(elemento.querySelector('.em-breve')).toBeNull();
    expect(textos(elemento, '.inicio-faturas .card__titulo')).toEqual(['Próximas faturas']);
    expect(textos(elemento, '.inicio-fatura__nome')).toEqual(['Cartão Horizonte · novembro', 'Cartão Horizonte · dezembro']);
    expect(elemento.querySelector('a.inicio-fatura__nome')?.getAttribute('href')).toBe('/cartoes/7/faturas/2026-11');
    expect(textos(elemento, '.inicio-fatura__meta')).toEqual(['venceu em 05/11 · pendente', 'aberta · fecha 03/12 · vence 10/12', 'disponível R$ 732,65']);
    expect(textos(elemento, '.inicio-fatura__venceu')).toEqual(['venceu em 05/11']);
    expect(textos(elemento, '.inicio-fatura__valor .flux-num').map((texto) => texto.replace(/\s/g, ' '))).toEqual(['R$ 265,20', 'R$ 1.113,69']);
    expect(textos(elemento, '.inicio-fatura__pilula')).toEqual(['Venceu']);
    expect(elemento.querySelector('.inicio-faturas a.flux-link')?.getAttribute('href')).toBe('/cartoes');
    expect(elemento.querySelector('.cabecalho__acoes a[href="/importacao"]')?.textContent?.trim()).toBe('Importar extrato');
  });

  it('o pagamento de fatura nos últimos abre o diálogo dele, e a tela recarrega quando ele muda (Fatia 05b)', () => {
    const pagamento: ItemDaLista = { ...padaria, id: 40, tipo: 'PAGAMENTO_FATURA', descricao: 'Pagamento da fatura de outubro de 2026', valor: -265.2,
      cartaoId: 7, cartaoNome: 'Cartão Horizonte', faturaPagaMes: '2026-10' };
    const { elemento, dialogo, fechamento, lancamentos } = criar(() => of(comContas), novembro, [pagamento]);
    expect(textos(elemento, '.inicio-ultimos .linha__titulo')).toEqual(['Pagamento da fatura de outubro']);
    elemento.querySelector<HTMLButtonElement>('.inicio-ultimos .linha')?.click();
    const [componente, configuracao] = dialogo.open.mock.calls[0] as unknown as [unknown, { data: unknown }];
    expect(componente).toBe(PagamentoDialogo);
    expect(configuracao.data).toEqual({ cartaoId: null, mes: null, pagamentoId: 40, hoje: '2026-11-06' });
    fechamento.next('salvo');
    expect(lancamentos.ultimos).toHaveBeenCalledTimes(2);
  });

  it("sem cartão, 'Próximas faturas' convida a cadastrar; sem a lista de cartões, ele some", () => {
    const semCartao = criar(() => of(comContas), novembro, [padaria], () => of({ ativos: [], arquivados: [] }));
    expect(textos(semCartao.elemento, '.inicio-faturas__vazio')).toEqual(['Cadastre um cartão para ver as faturas aqui.']);
    expect(semCartao.elemento.querySelector('.inicio-faturas a[href="/cartoes?novo=cartao"]')?.textContent?.trim()).toBe('Novo cartão');
    TestBed.resetTestingModule();
    const comErro = criar(() => of(comContas), novembro, [padaria], () => throwError(() => new HttpErrorResponse({ status: 500 })));
    expect(comErro.elemento.querySelector('.inicio-faturas')).toBeNull();
  });

  it('com contas, mostra o saldo total, os investimentos e a lista, com cada conta levando aos lançamentos dela', () => {
    const { elemento } = criar(() => of(comContas));
    expect(elemento.querySelector('app-saldo-em-destaque .flux-cartao-destaque__valor .valor__texto')?.textContent).toBe('R$\u00a019.218,40');
    expect(elemento.querySelector('app-saldo-em-destaque .flux-cartao-destaque__rodape')?.textContent).toContain('2 contas ativas');
    expect(elemento.querySelector('.flux-cartao-destaque__pilula')?.textContent).toBe('Investimentos: R$\u00a015.000,00');
    expect(textos(elemento, '.inicio-conta__nome')).toEqual(['Banco Horizonte', 'Reserva de emergência']);
    expect([...elemento.querySelectorAll('a.inicio-conta__nome')].map((link) => link.getAttribute('href')))
      .toEqual(['/lancamentos?conta=1', '/lancamentos?conta=2']);
    expect(elemento.querySelector('a[href="/contas"]')?.textContent).toBe('Ver todas');
    expect(elemento.querySelector('app-estado-vazio')).toBeNull();
  });

  it('total e investimentos negativos passam pelo app-valor, em vermelho', () => {
    const { elemento } = criar(() => of({ ...comContas, totais: { geral: -320, disponivel: -200, investimentos: -120 } }));
    const total = elemento.querySelector('app-saldo-em-destaque .flux-cartao-destaque__valor app-valor');
    expect(total?.classList).toContain('flux-valor--negativo');
    expect(total?.querySelector('.valor__texto')?.textContent).toBe('−R$\u00a0320,00');
    const investimentos = elemento.querySelector('.flux-cartao-destaque__pilula app-valor');
    expect(investimentos?.classList).toContain('flux-valor--negativo');
    expect(investimentos?.querySelector('.valor__texto')?.textContent).toBe('−R$\u00a0120,00');
    expect(investimentos?.querySelector('.flux-visualmente-oculto')?.textContent).toBe('menos R$\u00a0120,00');
  });

  it('sem investimento, não mostra a pílula de investimentos', () => {
    const { elemento } = criar(() => of({ ...comContas, ativas: [comContas.ativas[0]] }));
    expect(elemento.querySelector('.flux-cartao-destaque__pilula')).toBeNull();
    expect(elemento.querySelector('app-saldo-em-destaque .flux-cartao-destaque__rodape')?.textContent).toContain('1 conta ativa');
  });

  it('mostra o mês e os últimos lançamentos, com os totais da API', () => {
    const { elemento, lancamentos } = criar(() => of(comContas));
    expect(lancamentos.listar).toHaveBeenCalledWith({
      mes: '2026-11', conta: null, cartao: null, categoria: null, tipo: null, busca: '', previstos: false,
    });
    expect(textos(elemento, '.inicio-mes .card__titulo')).toEqual(['Novembro']);
    expect(textos(elemento, '.inicio-mes .valor__texto')).toEqual(['+R$ 4.769,13', '+R$ 8.491,28', '−R$ 3.722,15']);
    expect(textos(elemento, '.inicio-mes__rotulo')).toEqual(['Entradas · 3', 'Saídas · 11']);
    expect(textos(elemento, '.inicio-ultimos .card__titulo')).toEqual(['Últimos lançamentos']);
    expect(textos(elemento, '.linha__titulo')).toEqual(['Padaria Central']);
    expect(textos(elemento, '.linha__meta-texto.flux-so-desktop')).toEqual(['Banco Horizonte · hoje']);
    expect(elemento.querySelector('.inicio-ultimos a.flux-link')?.textContent).toBe('Ver todos');
    expect([...elemento.querySelectorAll('.inicio-mes__acoes a')].map((link) => [link.textContent, link.getAttribute('href')]))
      .toEqual([['Ver relatório', '/relatorios'], ['Ver lançamentos', '/lancamentos']]);
  });

  it('com contas e nenhum lançamento, some o mês e "Últimos lançamentos" convida a lançar', () => {
    const { elemento, dialogo, fechamento, lancamentos } = criar(() => of(comContas), semNada, []);
    expect(elemento.querySelector('.inicio-mes')).toBeNull();
    expect(textos(elemento, '.inicio-ultimos__vazio')).toEqual(['Nenhum lançamento ainda.']);
    (elemento.querySelector('.inicio-ultimos__novo') as HTMLButtonElement).click();
    expect(dialogo.open).toHaveBeenCalledTimes(1);
    fechamento.next('salvo');
    expect(lancamentos.ultimos).toHaveBeenCalledTimes(2);
  });

  it('sem contas ativas, convida a cadastrar a primeira, sem o botão de lançar', () => {
    const { elemento } = criar(() => of({ ativas: [], arquivadas: [], totais: { geral: 0, disponivel: 0, investimentos: 0 } }));
    expect(elemento.querySelector('app-estado-vazio h2')?.textContent).toBe('Comece pelas suas contas');
    expect(elemento.querySelector('app-estado-vazio p')?.textContent).toContain('As categorias padrão já estão prontas para usar.');
    expect(elemento.querySelector('app-estado-vazio a')?.getAttribute('href')).toBe('/contas?nova=conta');
    expect(elemento.querySelector('app-saldo-em-destaque')).toBeNull();
    expect(textos(elemento, '.cabecalho__acoes button')).toEqual([]);
  });

  it('um importado restaurado pelo aviso curto recarrega o mês e os últimos (Fatia 04a)', () => {
    const { lancamentos, restaurado } = criar(() => of(comContas));
    expect(lancamentos.ultimos).toHaveBeenCalledTimes(1);
    restaurado.next();
    expect(lancamentos.listar).toHaveBeenCalledTimes(2);
    expect(lancamentos.ultimos).toHaveBeenCalledTimes(2);
  });

  it('se a lista de contas falhar, avisa e continua mostrando o resto', () => {
    const { elemento } = criar(() => throwError(() => new HttpErrorResponse({ status: 500 })));
    expect(elemento.querySelector('[role="alert"]')?.textContent).toContain('Não foi possível carregar o saldo das contas.');
    expect(elemento.querySelectorAll('.inicio-faturas')).toHaveLength(1);
  });

  it('o card A confirmar mostra 6 e e mais 3 até 02/12', () => {
    const ocorrencias = Array.from({ length: 9 }, (_, indice) => ({
      recorrenciaId: indice + 1,
      periodo: '2026-11-01',
      data: indice === 0 ? '2026-11-05' : `2026-11-${String(6 + indice).padStart(2, '0')}`,
      dataNaLista: null,
      descricao: `Prevista ${indice + 1}`,
      tipo: 'DESPESA' as const,
      valor: -100 - indice,
      valorPrevisto: 100 + indice,
      valorVaria: false,
      contaId: 1,
      contaNome: 'Banco Horizonte',
      cartaoId: null,
      cartaoNome: null,
      cartaoCor: null,
      categoriaId: null,
      categoriaNome: null,
      categoriaMaeNome: null,
      atrasada: indice === 0,
      visivelAte: indice === 0 ? '2027-01-04' : null,
    } satisfies Ocorrencia));
    const { elemento } = criar(
      () => of(comContas), novembro, [padaria], () => of(comCartao),
      () => of({ ate: '2026-12-02', recorrencias: 9, ocorrencias }),
    );
    expect(elemento.querySelector('.inicio-confirmar .card__titulo')?.textContent).toBe('A confirmar');
    expect(elemento.querySelector('.inicio-confirmar__nota')?.textContent).toBe('A atrasada e o que vence até quarta, 02/12');
    expect(textos(elemento, '.inicio-confirmar__lista .flux-ocorrencia__titulo')).toEqual([
      'Prevista 1', 'Prevista 2', 'Prevista 3', 'Prevista 4', 'Prevista 5', 'Prevista 6',
    ]);
    // No celular, só as 3 primeiras: as outras têm a classe que as esconde abaixo de 960 px.
    expect(Array.from(elemento.querySelectorAll('.inicio-confirmar__lista > li'))
      .map((linha) => linha.classList.contains('inicio-confirmar__a-mais'))).toEqual([false, false, false, true, true, true]);
    expect(textos(elemento, '.inicio-confirmar__mais.flux-so-desktop')).toEqual(['e mais 3 até 02/12']);
    expect(textos(elemento, '.inicio-confirmar__mais.flux-so-celular')).toEqual(['e mais 6 até 02/12']);
    expect(elemento.querySelector('.inicio-confirmar a[href="/recorrencias"]')?.textContent?.trim()).toBe('Ver todas');
  });

  it('sem nada a confirmar', () => {
    const { elemento } = criar(
      () => of(comContas), novembro, [padaria], () => of(comCartao),
      () => of({ ate: '2026-12-02', recorrencias: 4, ocorrencias: [] }),
    );
    expect(elemento.querySelector('.inicio-confirmar__vazio')?.textContent).toBe('Nada a confirmar nos próximos 7 dias.');
    expect(elemento.querySelector('.inicio-confirmar a[href="/recorrencias"]')?.textContent?.trim()).toBe('Ver recorrências');
  });

  it('sem recorrência, o convite', () => {
    const { elemento } = criar(
      () => of(comContas), novembro, [padaria], () => of(comCartao),
      () => of({ ate: '2026-12-02', recorrencias: 0, ocorrencias: [] }),
    );
    expect(elemento.querySelector('.inicio-confirmar__vazio')?.textContent)
      .toBe('Cadastre o salário, o aluguel e as assinaturas para ver o que vem por aí.');
    const convite = elemento.querySelector<HTMLAnchorElement>('.inicio-confirmar a[href="/recorrencias?nova=recorrencia"]');
    expect(convite?.textContent?.trim()).toBe('Nova recorrência');
  });

  it('o aviso da projeção mostra a primeira conta negativa e leva à projeção', () => {
    const { elemento } = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({ ate: '2026-11-13', recorrencias: 0, ocorrencias: [] }),
      () => of({
        contas: [{
          contaId: 1,
          contaNome: 'Banco Horizonte',
          hoje: 4218.4,
          primeiroNegativo: '2026-12-01',
          menor: -2397.95,
          diaDoMenor: '2026-12-04',
        }],
      }),
    );
    const alerta = elemento.querySelector<HTMLElement>('.inicio-aviso-projecao') as HTMLElement;
    expect([
      alerta.querySelector('.flux-alerta__titulo')?.textContent,
      alerta.querySelector('p')?.textContent,
      alerta.querySelector('a')?.textContent?.trim(),
      alerta.querySelector('a')?.getAttribute('href'),
    ]).toEqual([
      'Banco Horizonte pode ficar no negativo em 01/12',
      'O menor saldo previsto é −R$\u00a02.397,95, em 04/12.',
      'Ver projeção',
      '/projecao',
    ]);
    expect(alerta.previousElementSibling?.classList.contains('inicio-contas')).toBe(true);
    expect(alerta.nextElementSibling?.classList.contains('inicio-movimento')).toBe(true);
  });

  it('com mais de uma conta negativa diz quantas mais', () => {
    const { elemento } = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({ ate: '2026-11-13', recorrencias: 0, ocorrencias: [] }),
      () => of({ contas: [
        { contaId: 5, contaNome: 'Carteira', hoje: -317.7, primeiroNegativo: '2026-11-06', menor: -317.7, diaDoMenor: '2026-11-06' },
        { contaId: 6, contaNome: 'Conta conjunta', hoje: 100, primeiroNegativo: '2026-11-28', menor: -551, diaDoMenor: '2026-11-28' },
        {
          contaId: 1,
          contaNome: 'Banco Horizonte',
          hoje: 4218.4,
          primeiroNegativo: '2026-12-01',
          menor: -2397.95,
          diaDoMenor: '2026-12-04',
        },
      ] }),
    );
    const alerta = elemento.querySelector<HTMLElement>('.inicio-aviso-projecao') as HTMLElement;
    expect([
      alerta.querySelector('.flux-alerta__titulo')?.textContent,
      alerta.querySelector('p')?.textContent,
    ]).toEqual([
      'Carteira está no negativo hoje',
      'O menor saldo previsto é −R$\u00a0317,70, hoje. Mais 2 contas podem ficar no negativo.',
    ]);
  });

  it('a linha do orçamento no card do mês', () => {
    const { elemento } = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({ ate: '2026-11-13', recorrencias: 0, ocorrencias: [] }),
      () => of({ contas: [] }),
      () => of(NOVEMBRO),
    );
    const linha = elemento.querySelector<HTMLElement>('.inicio-orcamento')!;
    expect(linha.classList.contains('inicio-orcamento--perto')).toBe(true);
    expect(linha.querySelector('.flux-so-desktop')?.textContent)
      .toBe('Orçamento: R$\u00a06.918,35 de R$\u00a07.250,00 · 4 perto do limite e 2 acima');
    expect(linha.querySelector('.flux-so-celular')?.textContent)
      .toBe('Orçamento: 95,4% de R$\u00a07.250,00 · 2 acima');
    expect(linha.querySelector<HTMLAnchorElement>('a')?.getAttribute('href')).toBe('/orcamento');
    expect(linha.querySelector<HTMLElement>('.inicio-orcamento__barra span')?.style.width)
      .toBe(`${barraDoLimite(6918.35, 0, 7250).gasto}%`);

    TestBed.resetTestingModule();
    const vazio = criar(() => of(comContas));
    expect(vazio.elemento.querySelector('.inicio-orcamento')).toBeNull();
  });

  it('sem conta negativa ou com erro, não há aviso', () => {
    const vazio = criar(() => of(comContas));
    expect(vazio.elemento.querySelector('.inicio-aviso-projecao')).toBeNull();
    TestBed.resetTestingModule();
    const erro = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({ ate: '2026-11-13', recorrencias: 0, ocorrencias: [] }),
      () => throwError(() => new HttpErrorResponse({ status: 500 })),
    );
    expect(erro.elemento.querySelector('.inicio-aviso-projecao')).toBeNull();
  });

  it('na demo, a dica com os motivos dos dados', () => {
    localStorage.clear();
    const orcamentoDaDemo = {
      ...DEZEMBRO_VAZIO,
      mes: '2026-12',
      categorias: [{ nome: 'Alimentação', passou: 0, subcategorias: [{ nome: 'Delivery', passou: 12.3, subcategorias: [] }] }],
    } as unknown as OrcamentoDoMes;
    const { elemento, auth, fixture } = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({
        ate: '2026-12-09',
        recorrencias: 2,
        ocorrencias: [{
          recorrenciaId: 3,
          periodo: '2026-11',
          data: '2026-11-29',
          dataNaLista: null,
          descricao: 'Conta de água Fictícia',
          tipo: 'DESPESA',
          valor: -148.2,
          valorPrevisto: -148.2,
          valorVaria: false,
          contaId: 1,
          contaNome: 'Banco Aurora',
          cartaoId: null,
          cartaoNome: null,
          cartaoCor: null,
          categoriaId: 1,
          categoriaNome: 'Moradia',
          categoriaMaeNome: null,
          atrasada: true,
          visivelAte: null,
        }],
      } satisfies AConfirmar),
      () => of({
        contas: [{
          contaId: 1,
          contaNome: 'Banco Aurora',
          hoje: 3700,
          primeiroNegativo: '2027-01-04',
          menor: -500,
          diaDoMenor: '2027-01-05',
        }],
      } as AvisoDaProjecao),
      () => of(orcamentoDaDemo),
    );
    auth.usuario.set({
      id: 7,
      nome: 'Visitante',
      email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
      demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
    });
    fixture.detectChanges();
    const card = elemento.querySelector('.dica-da-demo') as HTMLElement;
    expect(elemento.querySelector('.flux-conteudo > .flux-card')?.classList.contains('dica-da-demo')).toBe(true);
    expect(card.querySelector('h2')?.textContent).toBe('Por onde começar');
    expect(card.querySelector('button')?.getAttribute('aria-label')).toBe('Fechar a dica');
    expect(card.querySelector('.dica-da-demo__introducao')?.textContent)
      .toBe('12 meses de dados fictícios, de dezembro de 2025 até hoje. Experimente:');
    expect(Array.from(card.querySelectorAll('article b')).map((item) => item.textContent)).toEqual([
      'Orçamento',
      'Importação',
      'A confirmar',
      'Projeção',
    ]);
    expect(Array.from(card.querySelectorAll('article p')).map((item) => item.textContent)).toEqual([
      'Delivery passou do limite em dezembro.',
      'Use o extrato de exemplo: as regras categorizam e uma linha confirma a conta de água.',
      'Conta de água Fictícia está atrasada desde 29/11.',
      'Banco Aurora fica negativo em 04/01.',
    ]);
    expect(Array.from(card.querySelectorAll('article a')).map((item) => item.textContent)).toEqual([
      'Ver orçamento',
      'Usar o exemplo',
      'Ver a confirmar',
      'Ver projeção',
    ]);
    expect(Array.from(card.querySelectorAll('a')).map((link) => link.getAttribute('href')))
      .toEqual(['/orcamento', '/importacao', '/recorrencias', '/projecao']);
  });

  it('sem dado, os textos gerais; fechar grava a chave; o comum não vê a dica', () => {
    localStorage.clear();
    const { elemento, auth, fixture } = criar(() => of(comContas));
    auth.usuario.set({
      id: 7,
      nome: 'Visitante',
      email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
      demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
    });
    fixture.detectChanges();
    expect(Array.from(elemento.querySelectorAll('.dica-da-demo article p')).map((motivo) => motivo.textContent)).toEqual([
      'Veja o gasto do mês contra os limites.',
      'Use o extrato de exemplo: as regras categorizam e uma linha confirma a conta de água.',
      'Confirme o que vence nos próximos dias.',
      'Veja o saldo previsto dos próximos meses.',
    ]);
    (elemento.querySelector('.dica-da-demo button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(elemento.querySelector('.dica-da-demo')).toBeNull();
    expect(localStorage.getItem('flux-dica-demo-7')).toBe('1');
    TestBed.resetTestingModule();
    const recriada = criar(() => of(comContas));
    recriada.auth.usuario.set({
      id: 7,
      nome: 'Visitante',
      email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
      demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
    });
    recriada.fixture.detectChanges();
    expect(recriada.elemento.querySelector('.dica-da-demo')).toBeNull();
    localStorage.clear();
    TestBed.resetTestingModule();
    const getItem = vi.spyOn(Storage.prototype, 'getItem');
    const comum = criar(() => of(comContas));
    expect(comum.elemento.querySelector('.dica-da-demo')).toBeNull();
    expect(localStorage.length).toBe(0);
    expect(getItem).not.toHaveBeenCalled();
    getItem.mockRestore();
  });

  it('prioriza uma linha que passou antes de qualquer subcategoria', () => {
    const orcamento = {
      ...DEZEMBRO_VAZIO,
      mes: '2026-12',
      categorias: [
        { nome: 'Alimentação', passou: 0, subcategorias: [{ nome: 'Delivery', passou: 12.3, subcategorias: [] }] },
        { nome: 'Transporte', passou: 50, subcategorias: [] },
      ],
    } as unknown as OrcamentoDoMes;
    const { elemento, auth, fixture } = criar(
      () => of(comContas),
      novembro,
      [padaria],
      () => of(comCartao),
      () => of({ ate: '2026-12-09', recorrencias: 0, ocorrencias: [] }),
      () => of({ contas: [] }),
      () => of(orcamento),
    );
    auth.usuario.set({
      id: 7,
      nome: 'Visitante',
      email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
      demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
    });
    fixture.detectChanges();
    expect(elemento.querySelector('.dica-da-demo article p')?.textContent).toBe('Transporte passou do limite em dezembro.');
  });
});
