import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { Categoria, ListaDeCategorias } from '../../categorias/categorias.service';
import { LinhaDaPrevia, Previa } from '../importacao.service';
import { DadosDoSeletor, EscolhaDoSeletor } from '../seletor-de-categoria/seletor-de-categoria';
import { ConfirmacaoDaRevisao, Revisao } from './revisao';

function categoria(id: number, nome: string, natureza: 'DESPESA' | 'RECEITA', subcategorias: Categoria[] = []): Categoria {
  return { id, nome, natureza, categoriaMaeId: null, nomeDaMae: null, arquivadaEm: null, subcategorias };
}

const categorias: ListaDeCategorias = {
  despesas: { ativas: [categoria(1, 'Alimentação', 'DESPESA', [categoria(5, 'Restaurante', 'DESPESA')])], arquivadas: [] },
  receitas: { ativas: [categoria(7, 'Salário', 'RECEITA')], arquivadas: [] },
};

const categoriasComLigacoes: ListaDeCategorias = {
  despesas: {
    ativas: [
      categoria(3, 'Moradia', 'DESPESA', [categoria(4, 'Contas da casa', 'DESPESA')]),
      categoria(6, 'Outras despesas', 'DESPESA'),
    ],
    arquivadas: [],
  },
  receitas: { ativas: [categoria(7, 'Salário', 'RECEITA')], arquivadas: [] },
};

function linha(parcial: Partial<LinhaDaPrevia>): LinhaDaPrevia {
  return { linha: 1, data: '2026-11-05', descricao: 'CAFE DA ESQUINA', valor: -6, situacao: 'NOVA', motivo: null, marcada: true,
    futuro: false, erro: null, parecido: null, sugestao: null, ...parcial };
}

/** A ordem da API: data mais recente primeiro; no mesmo dia, a linha de baixo do arquivo em cima. */
const previa: Previa = {
  hash: 'abc', formato: 'OFX', nomeArquivo: 'extrato.ofx', contaId: 1, contaNome: 'Banco Horizonte', dataSaldoInicial: '2026-10-01',
  dataInicio: '2026-09-29', dataFim: '2026-11-16', arquivoRepetido: null, outraConta: null, perfil: null,
  origens: [{ nomeArquivo: 'extrato-outubro.ofx', importadaEm: '2026-11-04T23:41:00Z' }],
  linhas: [
    linha({ linha: 9, data: '2026-11-16', descricao: 'DEB AUTOMATICO SEGURO', valor: -89.9, marcada: false, futuro: true }),
    linha({ linha: 4, data: '2026-11-06', descricao: 'UBER TRIP', valor: -23.9, situacao: 'PROVAVEL', marcada: false,
      parecido: { descricao: 'Uber', data: '2026-11-06', manual: true, excluido: false, criadoEm: '2026-11-06T13:00:00Z', excluidoEm: null } }),
    linha({ linha: 7 }),
    linha({ linha: 6, descricao: 'CAFÉ DA ESQUINA' }),
    linha({ linha: 3, data: '2026-09-29', descricao: 'TARIFA', valor: -29.9, situacao: 'ANTES_DO_SALDO_INICIAL', marcada: false }),
    linha({ linha: 2, data: '2026-11-01', descricao: 'SAQUE', valor: -300, situacao: 'JA_IMPORTADA', marcada: false,
      parecido: { descricao: 'SAQUE', data: '2026-11-01', manual: false, excluido: true, criadoEm: '2026-11-04T23:41:00Z',
        excluidoEm: '2026-11-06T12:00:00Z' } }),
    linha({ linha: 1, data: '2026-11-03', descricao: 'IOF ADICIONAL', valor: 0, situacao: 'FORA', motivo: 'VALOR_ZERO', marcada: false }),
  ],
};

const previaComLigacoes: Previa = {
  ...previa,
  contaNome: 'Banco Horizonte',
  linhas: [
    linha({
      linha: 21,
      data: '2026-11-25',
      descricao: 'DEB AUT NETFIBRA 26',
      valor: -119.9,
      candidatas: [
        { recorrenciaId: 1, periodo: '2026-11-01', data: '2026-11-26', descricao: 'Internet Fictícia', valor: -119.9,
          valorVaria: false, atrasada: false, categoriaId: 4 },
        { recorrenciaId: 16, periodo: '2026-11-01', data: '2026-11-24', descricao: 'Plano do celular Fictício', valor: -115,
          valorVaria: false, atrasada: true, categoriaId: 4 },
      ],
      ligacao: { recorrenciaId: 1, periodo: '2026-11-01' },
    }),
    linha({
      linha: 22,
      data: '2026-11-24',
      descricao: 'PIX ENVIADO MARIA FICT',
      valor: -180,
      sugestao: { regraId: 33, posicao: 3, condicao: 'CONTEM', texto: 'maria', categoriaId: 6, descricao: null },
      candidatas: [{ recorrenciaId: 2, periodo: '2026-11-23', data: '2026-11-27', descricao: 'Diarista Fictícia', valor: -180,
        valorVaria: false, atrasada: false, categoriaId: 3 }],
      ligacao: { recorrenciaId: 2, periodo: '2026-11-23' },
    }),
    linha({
      linha: 23,
      data: '2026-11-24',
      descricao: 'DEB AUT CELULAR',
      valor: -115,
      candidatas: [
        { recorrenciaId: 16, periodo: '2026-11-01', data: '2026-11-24', descricao: 'Plano do celular Fictício', valor: -115,
          valorVaria: false, atrasada: true, categoriaId: 4 },
        { recorrenciaId: 1, periodo: '2026-11-01', data: '2026-11-26', descricao: 'Internet Fictícia', valor: -119.9,
          valorVaria: false, atrasada: false, categoriaId: 4 },
      ],
      ligacao: { recorrenciaId: 16, periodo: '2026-11-01' },
    }),
    linha({
      linha: 24,
      data: '2026-11-03',
      descricao: 'TED ALUGUEL IMOB FICT',
      valor: -1850,
      situacao: 'PROVAVEL',
      marcada: false,
      parecido: {
        descricao: 'Aluguel Fictício',
        data: '2026-11-01',
        manual: true,
        excluido: false,
        criadoEm: '2026-11-01T12:00:00Z',
        excluidoEm: null,
        recorrencia: { recorrenciaId: 7, descricao: 'Aluguel Fictício', frequencia: 'MENSAL', periodo: '2026-11-01' },
      },
      candidatas: [],
    }),
  ],
};

describe('Revisao', () => {
  function criar(atual: Previa = previa, escolha: EscolhaDoSeletor | undefined = undefined, lista: ListaDeCategorias = categorias,
    hoje = '2026-11-10') {
    const dialogo = { open: vi.fn(() => ({ afterClosed: () => of(escolha) })) };
    TestBed.configureTestingModule({ imports: [Revisao], providers: [{ provide: MatDialog, useValue: dialogo }] });
    const fixture = TestBed.createComponent(Revisao);
    fixture.componentRef.setInput('previa', atual);
    fixture.componentRef.setInput('categorias', lista);
    fixture.componentRef.setInput('hoje', hoje);
    const emitidas: ConfirmacaoDaRevisao[] = [];
    const contas: number[] = [];
    fixture.componentInstance.importar.subscribe((confirmacao) => emitidas.push(confirmacao));
    fixture.componentInstance.trocarConta.subscribe((conta) => contas.push(conta));
    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;
    const atualizar = () => fixture.detectChanges();
    return { fixture, elemento, atualizar, dialogo, emitidas, contas };
  }

  function textos(elemento: HTMLElement, seletor: string): string[] {
    return Array.from(elemento.querySelectorAll(seletor)).map((no) => no.textContent?.trim().replace(/\s+/g, ' ') ?? '');
  }

  /** A caixa pelo texto do <label> dela (todo campo tem label). */
  function caixa(elemento: HTMLElement, rotulo: string): HTMLInputElement {
    const label = Array.from(elemento.querySelectorAll('label.revisao__caixa')).find((item) => item.textContent?.trim() === rotulo);
    return label?.querySelector('input') as HTMLInputElement;
  }

  function botao(elemento: HTMLElement, texto: string): HTMLButtonElement {
    return Array.from(elemento.querySelectorAll<HTMLButtonElement>('button')).find((item) => item.textContent?.trim() === texto) as HTMLButtonElement;
  }

  function seletor(elemento: HTMLElement, linha: number): HTMLSelectElement {
    return elemento.querySelector(`#revisao-ligar-${linha}`) as HTMLSelectElement;
  }

  function ligar(elemento: HTMLElement, atualizar: () => void, linha: number, valor: string): void {
    const campo = seletor(elemento, linha);
    campo.value = valor;
    campo.dispatchEvent(new Event('change'));
    atualizar();
  }

  it('começa com as novas marcadas, menos a futura, e a barra só conta (decisões 18 e 21)', () => {
    const { elemento, atualizar } = criar();
    expect(textos(elemento, '.revisao__numero')).toEqual(['4', '1', '2']);
    expect(elemento.querySelector('.revisao__faixa-regras')).toBeNull();
    expect(textos(elemento, '.revisao__nota')[0]).toBe('3 novas e 1 provável duplicada');
    expect(textos(elemento, '.revisao__nome-do-grupo')).toEqual(['Novas · 3', 'Prováveis duplicadas · 1']);
    expect(textos(elemento, '.revisao__nota-do-grupo')).toEqual([
      'a futura vem desmarcada', 'vêm desmarcadas: marque só se não for o mesmo lançamento']);
    expect(caixa(elemento, 'Importar DEB AUTOMATICO SEGURO de 16/11').checked).toBe(false);
    expect(caixa(elemento, 'Importar CAFE DA ESQUINA de 05/11').checked).toBe(true);
    expect(caixa(elemento, 'Importar UBER TRIP de 06/11').checked).toBe(false);
    expect(textos(elemento, '.revisao__resumo')[0]).toBe('2 de 4 marcadas. As desmarcadas, as já importadas e as de fora não entram.');
    expect(botao(elemento, 'Importar 2 lançamentos')).toBeDefined();
    expect(elemento.textContent).toContain('Parece com "Uber", lançado à mão em 06/11.');
    expect(elemento.textContent).toContain('Agendado no banco: marque se quiser lançar.');
    expect(elemento.querySelector('#revisao-fora')).toBeNull();
    (Array.from(elemento.querySelectorAll<HTMLButtonElement>('.revisao__alternar')).find((item) => item.textContent?.startsWith('Ficam de fora')))?.click();
    atualizar();
    expect(textos(elemento, '#revisao-fora .revisao__pilula')).toEqual(['Antes do saldo inicial (01/10/2026)', 'Valor zero']);
    expect(textos(elemento, '#revisao-fora .revisao__explica-grupo')).toEqual(['Não entram e não dá para marcar. A data do saldo inicial '
      + 'muda em Contas, se o extrato estiver certo e o saldo inicial, não.']);
    expect(elemento.querySelector('#revisao-ja')).toBeNull();
    expect(Array.from(elemento.querySelectorAll('.revisao__linha input[type="checkbox"]')).every((item) => item.closest('label') !== null))
      .toBe(true);
  });

  it('marca e desmarca a linha, o grupo e todas; sem nenhuma, o botão trava', () => {
    const { elemento, atualizar } = criar();
    caixa(elemento, 'Importar UBER TRIP de 06/11').click();
    atualizar();
    expect(textos(elemento, '.revisao__resumo b')).toEqual(['3 de 4']);
    botao(elemento, 'Marcar todas').click();
    atualizar();
    expect(textos(elemento, '.revisao__resumo b')).toEqual(['4 de 4']);
    expect((elemento.querySelector('.revisao__todas input') as HTMLInputElement).checked).toBe(true);
    (elemento.querySelector('.revisao__todas input') as HTMLInputElement).click();
    atualizar();
    expect(textos(elemento, '.revisao__resumo b')).toEqual(['0 de 4']);
    const importar = botao(elemento, 'Marque ao menos uma linha.');
    expect(importar.disabled).toBe(true);
  });

  it('a categoria vem do seletor e, com "usar também", vai para as iguais; as escolhas saem com ela (decisão 20)', () => {
    const { fixture, elemento, atualizar, dialogo, emitidas } = criar(previa, { categoriaId: 5, usarNasIguais: true });
    (elemento.querySelector('button[aria-label="Categoria de CAFE DA ESQUINA: Sem categoria"]') as HTMLButtonElement).click();
    atualizar();

    const dados = (dialogo.open.mock.calls[0] as unknown as [unknown, { data: DadosDoSeletor }])[1].data;
    expect(dados.iguais).toBe(1);
    expect(dados.receita).toBe(false);
    expect(dados.regra).toBeNull();
    expect(dados.opcoes).toEqual([{ id: 1, nome: 'Alimentação', sub: false }, { id: 5, nome: 'Restaurante', sub: true }]);
    expect(textos(elemento, '.revisao__categoria')).toEqual(['Sem categoria', 'Alimentação › Restaurante', 'Alimentação › Restaurante',
      'Sem categoria']);
    botao(elemento, 'Importar 2 lançamentos').click();
    expect(emitidas).toEqual([{
      escolhas: [{ linha: 7, categoriaId: 5, descricao: null }, { linha: 6, categoriaId: 5, descricao: null }],
      aMao: [{ contaId: 1, descricaoBanco: 'CAFE DA ESQUINA', descricao: null, categoriaId: 5 },
        { contaId: 1, descricaoBanco: 'CAFÉ DA ESQUINA', descricao: null, categoriaId: 5 }],
      porRegras: 0,
    }]);

    // Depois do CATEGORIA_INVALIDA, a página manda a lista nova: a categoria que saiu some das linhas.
    fixture.componentRef.setInput('categorias', { ...categorias, despesas: { ativas: [categoria(1, 'Alimentação', 'DESPESA')], arquivadas: [] } });
    atualizar();
    expect(textos(elemento, '.revisao__categoria')).toEqual(['Sem categoria', 'Sem categoria', 'Sem categoria', 'Sem categoria']);
    botao(elemento, 'Importar 2 lançamentos').click();
    expect(emitidas[1]).toEqual({ escolhas: [{ linha: 7, categoriaId: null, descricao: null }, { linha: 6, categoriaId: null, descricao: null }],
      aMao: [], porRegras: 0 });
  });

  it('a linha que uma regra pega vem com a categoria e a descrição dela; o seletor vence a regra e a descrição fica (Fatia 04b)', () => {
    const regra = (posicao: number, texto: string, categoriaId: number, descricao: string | null) =>
      ({ regraId: 30 + posicao, posicao, condicao: 'CONTEM' as const, texto, categoriaId, descricao });
    const { elemento, atualizar, dialogo, emitidas } = criar({ ...previa, linhas: [
      linha({ linha: 7, descricao: 'PAG*UBERTRIP 8812', valor: -23.9, sugestao: regra(2, 'uber', 5, 'Uber') }),
      linha({ linha: 6, descricao: 'UBER EATS 991', valor: -52, sugestao: regra(1, 'uber eats', 1, null) }),
      linha({ linha: 8, descricao: 'PADARIA', valor: -9 }),
    ] }, { categoriaId: 1, usarNasIguais: false });

    // A faixa ganha a coluna das regras (decisão 14): "Categorizadas por regras" no desktop, "Por regras" no celular.
    expect(elemento.querySelector('.revisao__faixa')?.classList).toContain('revisao__faixa--com-regras');
    expect(textos(elemento, '.revisao__numero')).toEqual(['3', '2', '0', '0']);
    expect(textos(elemento, '.revisao__faixa-regras .flux-so-desktop')).toEqual(['Categorizadas por regras']);
    expect(textos(elemento, '.revisao__faixa-regras .flux-so-celular')).toEqual(['Por regras']);
    expect(textos(elemento, '.revisao__faixa-regras .revisao__nota')).toEqual(['mude no botão da categoria']);
    expect(textos(elemento, '.revisao__nota')[0]).toBe('3 novas e 0 prováveis duplicadas');
    expect(textos(elemento, '.revisao__descricao b')).toEqual(['Uber', 'UBER EATS 991', 'PADARIA']);
    expect(textos(elemento, '.revisao__banco')).toEqual(['No extrato: PAG*UBERTRIP 8812']);
    expect(textos(elemento, '.revisao__por')).toEqual(['pela 2ª regra', 'pela 1ª regra']);
    expect(textos(elemento, '.revisao__condicao-regra')).toEqual(['contém "uber"', 'contém "uber eats"']);
    expect(textos(elemento, '.revisao__categoria')).toEqual(['Alimentação › Restaurante', 'Alimentação', 'Sem categoria']);
    expect(elemento.querySelectorAll('.revisao__categoria--regra .revisao__icone-regra')).toHaveLength(2);
    expect(caixa(elemento, 'Importar Uber de 05/11').checked).toBe(true);

    (elemento.querySelector('button[aria-label="Categoria de Uber: Alimentação › Restaurante, sugerida pela 2ª regra"]') as HTMLButtonElement)
      .click();
    atualizar();
    const dados = (dialogo.open.mock.calls[0] as unknown as [unknown, { data: DadosDoSeletor }])[1].data;
    expect(dados.regra).toBe('Sugerida pela 2ª regra: contém "uber"');
    expect(dados.descricao).toBe('Uber');
    expect(dados.atual).toBe(5);
    expect(textos(elemento, '.revisao__categoria')).toEqual(['Alimentação', 'Alimentação', 'Sem categoria']);
    expect(textos(elemento, '.revisao__por')).toEqual(['pela 1ª regra']);
    expect(textos(elemento, '.revisao__condicao-regra')).toEqual(['contém "uber eats"']);
    expect(textos(elemento, '.revisao__numero')).toEqual(['3', '1', '0', '0']);
    expect(textos(elemento, '.revisao__descricao b')[0]).toBe('Uber');

    botao(elemento, 'Importar 3 lançamentos').click();
    expect(emitidas).toEqual([{
      escolhas: [{ linha: 7, categoriaId: 1, descricao: 'Uber' }, { linha: 6, categoriaId: 1, descricao: null },
        { linha: 8, categoriaId: null, descricao: null }],
      aMao: [{ contaId: 1, descricaoBanco: 'PAG*UBERTRIP 8812', descricao: 'Uber', categoriaId: 1 }],
      porRegras: 1,
    }]);
  });

  it('a linha ligada mostra a descrição, a categoria e a marca da recorrência, e o seletor com as candidatas (Fatia 07c)', () => {
    const { elemento } = criar(previaComLigacoes, undefined, categoriasComLigacoes, '2026-11-25');
    const campo = seletor(elemento, 21);
    const opcoes = Array.from(campo.options);

    expect(textos(elemento, '.revisao__descricao b')).toEqual([
      'Internet Fictícia', 'Diarista Fictícia', 'Plano do celular Fictício', 'TED ALUGUEL IMOB FICT',
    ]);
    expect(textos(elemento, '.revisao__banco')).toEqual([
      'No extrato: DEB AUT NETFIBRA 26', 'No extrato: PIX ENVIADO MARIA FICT', 'No extrato: DEB AUT CELULAR',
    ]);
    expect(textos(elemento, '.revisao__categoria')).toEqual([
      'Moradia › Contas da casa', 'Moradia', 'Moradia › Contas da casa', 'Sem categoria',
    ]);
    expect(elemento.querySelectorAll('.revisao__categoria--recorrencia')).toHaveLength(3);
    expect(textos(elemento, '.revisao__por-recorrencia')).toEqual(['pela recorrência', 'pela recorrência', 'pela recorrência']);
    expect(textos(elemento, '.revisao__regra-que-daria')).toEqual(['· a 3ª regra daria Outras despesas']);
    expect(campo.getAttribute('aria-label')).toBe('Ligar DEB AUT NETFIBRA 26 de 25/11 a');
    expect(opcoes.map((opcao) => opcao.text)).toEqual([
      'Internet Fictícia · qui, 26/11 · −R$\u00a0119,90',
      'Plano do celular Fictício · atrasada, 24/11 · −R$\u00a0115,00',
      'Não ligar',
    ]);
    expect(campo.value).toBe('1:2026-11-01');
    expect(opcoes[1].disabled).toBe(true);
    expect(textos(elemento, '.revisao__nota--ligadas')).toEqual(['3 ligadas a previstos']);
    expect(textos(elemento, '.revisao__resumo')).toEqual([
      '3 de 4 marcadas · 3 ligadas a previstos. As desmarcadas, as já importadas e as de fora não entram.',
    ]);
  });

  it('Não ligar volta a descrição do extrato e a categoria da regra; a ocorrência solta fica livre para outra linha', () => {
    const { elemento, atualizar } = criar(previaComLigacoes, undefined, categoriasComLigacoes, '2026-11-25');

    ligar(elemento, atualizar, 22, '');
    expect(textos(elemento, '.revisao__descricao b')).toEqual([
      'Internet Fictícia', 'PIX ENVIADO MARIA FICT', 'Plano do celular Fictício', 'TED ALUGUEL IMOB FICT',
    ]);
    expect(textos(elemento, '.revisao__banco')).toEqual(['No extrato: DEB AUT NETFIBRA 26', 'No extrato: DEB AUT CELULAR']);
    expect(textos(elemento, '.revisao__categoria')).toEqual([
      'Moradia › Contas da casa', 'Outras despesas', 'Moradia › Contas da casa', 'Sem categoria',
    ]);
    expect(textos(elemento, '.revisao__por')).toEqual(['pela 3ª regra']);
    expect(textos(elemento, '.revisao__por-recorrencia')).toEqual(['pela recorrência', 'pela recorrência']);
    expect(textos(elemento, '.revisao__resumo')).toEqual([
      '3 de 4 marcadas · 2 ligadas a previstos. As desmarcadas, as já importadas e as de fora não entram.',
    ]);

    ligar(elemento, atualizar, 21, '');
    expect(Array.from(seletor(elemento, 23).options).map((opcao) => ({ texto: opcao.text, disabled: opcao.disabled }))).toEqual([
      { texto: 'Plano do celular Fictício · atrasada, 24/11 · −R$\u00a0115,00', disabled: false },
      { texto: 'Internet Fictícia · qui, 26/11 · −R$\u00a0119,90', disabled: false },
      { texto: 'Não ligar', disabled: false },
    ]);
  });

  it('desmarcar solta a ligação e marcar de novo a devolve, se ninguém a pegou', () => {
    const { elemento, atualizar } = criar(previaComLigacoes, undefined, categoriasComLigacoes, '2026-11-25');

    caixa(elemento, 'Importar Plano do celular Fictício de 24/11').click();
    atualizar();
    expect(seletor(elemento, 23).disabled).toBe(true);
    expect(seletor(elemento, 23).value).toBe('');
    expect(Array.from(seletor(elemento, 21).options).map((opcao) => ({ texto: opcao.text, disabled: opcao.disabled }))).toEqual([
      { texto: 'Internet Fictícia · qui, 26/11 · −R$\u00a0119,90', disabled: false },
      { texto: 'Plano do celular Fictício · atrasada, 24/11 · −R$\u00a0115,00', disabled: false },
      { texto: 'Não ligar', disabled: false },
    ]);
    expect(textos(elemento, '.revisao__resumo')).toEqual([
      '2 de 4 marcadas · 2 ligadas a previstos. As desmarcadas, as já importadas e as de fora não entram.',
    ]);

    ligar(elemento, atualizar, 21, '16:2026-11-01');
    caixa(elemento, 'Importar DEB AUT CELULAR de 24/11').click();
    atualizar();
    expect(seletor(elemento, 23).value).toBe('');
    expect(textos(elemento, '.revisao__resumo')).toEqual([
      '3 de 4 marcadas · 2 ligadas a previstos. As desmarcadas, as já importadas e as de fora não entram.',
    ]);

    botao(elemento, 'Desmarcar todas').click();
    atualizar();
    botao(elemento, 'Marcar todas').click();
    atualizar();
    expect([seletor(elemento, 21).value, seletor(elemento, 22).value, seletor(elemento, 23).value])
      .toEqual(['16:2026-11-01', '2:2026-11-23', '']);
  });

  it('a categoria escolhida à mão vence a recorrência, e trocar a ligação não a muda', () => {
    const { elemento, atualizar } = criar(previaComLigacoes, { categoriaId: 6, usarNasIguais: false }, categoriasComLigacoes, '2026-11-25');

    const botaoDaCategoria = elemento.querySelector(
      'button[aria-label="Categoria de Internet Fictícia: Moradia › Contas da casa, pela recorrência"]',
    ) as HTMLButtonElement;
    botaoDaCategoria.click();
    atualizar();
    expect(textos(elemento, '.revisao__categoria')).toEqual([
      'Outras despesas', 'Moradia', 'Moradia › Contas da casa', 'Sem categoria',
    ]);
    expect(textos(elemento, '.revisao__por-recorrencia')).toEqual(['pela recorrência', 'pela recorrência']);
    expect(elemento.querySelector('.revisao__categoria--recorrencia')?.textContent?.trim()).toBe('Moradia');

    ligar(elemento, atualizar, 21, '');
    expect(textos(elemento, '.revisao__categoria')).toEqual([
      'Outras despesas', 'Moradia', 'Moradia › Contas da casa', 'Sem categoria',
    ]);
    expect(textos(elemento, '.revisao__por-recorrencia')).toEqual(['pela recorrência', 'pela recorrência']);
  });

  it('a confirmação leva a ocorrência, a descrição e a categoria da recorrência; a provável diz a confirmação à mão', () => {
    const { fixture, elemento, emitidas } = criar(previaComLigacoes, undefined, categoriasComLigacoes, '2026-11-25');
    const fatura: Previa = {
      ...previaComLigacoes,
      contaId: null,
      contaNome: null,
      dataSaldoInicial: null,
      cartaoId: 2,
      cartaoNome: 'Cartão Horizonte',
      fatura: { mes: '2026-12', fechamento: '2026-11-25', vencimento: '2026-12-05', situacao: 'ABERTA' },
    };

    expect(textos(elemento, '.revisao__meta > span')).toContain('Parece Aluguel Fictício de novembro, confirmado à mão em 01/11.');
    botao(elemento, 'Importar 3 lançamentos').click();
    expect(emitidas).toEqual([{
      escolhas: [
        { linha: 21, categoriaId: 4, descricao: 'Internet Fictícia', ocorrencia: { recorrenciaId: 1, periodo: '2026-11-01' } },
        { linha: 22, categoriaId: 3, descricao: 'Diarista Fictícia', ocorrencia: { recorrenciaId: 2, periodo: '2026-11-23' } },
        { linha: 23, categoriaId: 4, descricao: 'Plano do celular Fictício', ocorrencia: { recorrenciaId: 16, periodo: '2026-11-01' } },
      ],
      aMao: [],
      porRegras: 0,
    }]);
    fixture.componentRef.setInput('previa', fatura);
    fixture.detectChanges();
    expect(textos(elemento, '.revisao__meta > span')).toContain('Parece Aluguel Fictício de novembro, confirmado à mão em 01/11.');
  });

  it('sem linha para importar, mostra "Nada novo" e os avisos de outra conta e de arquivo repetido', () => {
    const { elemento, contas } = criar({
      ...previa,
      linhas: previa.linhas.filter((item) => item.situacao === 'JA_IMPORTADA' || item.situacao === 'FORA'),
      outraConta: { contaId: 1, contaNome: 'Banco Horizonte', finalDaConta: '5678' },
      arquivoRepetido: { importadoEm: '2026-11-04T23:41:00Z', contaId: 1, contaNome: 'Banco Horizonte', mesmaConta: false },
    });
    expect(textos(elemento, '.flux-alerta__titulo')).toEqual([
      'Este extrato é da conta final 5678, que você já importou em Banco Horizonte',
      'Este arquivo já foi importado em 04/11/2026 às 20:41, em Banco Horizonte']);
    expect(elemento.querySelectorAll('.flux-alerta--atencao')).toHaveLength(2);
    expect(elemento.querySelector('.estado-vazio__titulo')?.textContent).toBe('Nada novo neste arquivo');
    expect(elemento.querySelector('.estado-vazio__texto')?.textContent).toBe('As 2 linhas já foram importadas ou ficam de fora.');
    expect(elemento.querySelector('.revisao__barra')).toBeNull();
    botao(elemento, 'Importar em Banco Horizonte').click();
    expect(contas).toEqual([1]);
  });

  it('"Continuar em" fecha o aviso de outra conta; as já importadas dizem de onde vieram (as 3 mais recentes); no celular, os grupos '
    + 'viram pílulas (decisão 22)', () => {
    const ja = (numero: number, data: string) => linha({ linha: numero, data, descricao: `LINHA ${numero}`, situacao: 'JA_IMPORTADA',
      marcada: false, parecido: { descricao: `LINHA ${numero}`, data, manual: false, excluido: false, criadoEm: '2026-11-04T23:41:00Z',
        excluidoEm: null } });
    const { elemento, atualizar } = criar({
      ...previa,
      contaNome: 'Poupança',
      outraConta: { contaId: 1, contaNome: 'Banco Horizonte', finalDaConta: '5678' },
      linhas: [...previa.linhas.filter((item) => item.situacao !== 'JA_IMPORTADA'), ja(20, '2026-11-03'), ja(21, '2026-11-02'),
        ja(22, '2026-11-01'), ja(23, '2026-10-31')],
    });
    botao(elemento, 'Continuar em Poupança').click();
    atualizar();
    expect(elemento.querySelector('.flux-alerta--atencao')).toBeNull();

    expect(textos(elemento, '.revisao__chip')).toEqual(['Para importar 4', 'Já importadas 4', 'Ficam de fora 2']);
    expect(elemento.querySelector('.revisao__chip')?.getAttribute('aria-pressed')).toBe('true');
    (elemento.querySelectorAll<HTMLButtonElement>('.revisao__chip')[1]).click();
    atualizar();
    expect(elemento.querySelector('.revisao__importar')?.classList).toContain('revisao__oculto-no-celular');
    expect(textos(elemento, '#revisao-ja .revisao__explica-grupo')).toEqual(['Vieram de extrato-outubro.ofx, importado em 04/11/2026, e não '
      + 'entram de novo. As 3 mais recentes:']);
    expect(textos(elemento, '#revisao-ja .revisao__curta-descricao')).toEqual(['LINHA 20', 'LINHA 21', 'LINHA 22']);
  });

  it('no celular, a pílula "Ficam de fora" aparece sempre; sem nenhuma linha de fora, diz isso', () => {
    const { elemento, atualizar } = criar({ ...previa, linhas: [linha({ linha: 7 })] });
    expect(textos(elemento, '.revisao__nota')[0]).toBe('1 nova e 0 prováveis duplicadas');
    expect(textos(elemento, '.revisao__nota-do-grupo')).toEqual([]);
    expect(textos(elemento, '.revisao__chip')).toEqual(['Para importar 1', 'Ficam de fora 0']);
    (elemento.querySelectorAll<HTMLButtonElement>('.revisao__chip')[1]).click();
    atualizar();
    expect(elemento.querySelector('.revisao__importar')?.classList).toContain('revisao__oculto-no-celular');
    expect(elemento.querySelector('.revisao__nenhuma')?.textContent).toBe('Nenhuma linha fica de fora.');
  });

  it('na fatura (Fatia 05c), cada linha diz o que é, a provável e a já importada dizem a parcela, o pagamento fica de fora e a barra '
    + 'conta as parcelas criadas', () => {
    const parecido = { descricao: 'Sapatos de corrida', data: '2026-11-05', manual: true, excluido: false, criadoEm: '2026-11-06T13:00:00Z',
      excluidoEm: null };
    const daFatura: Previa = {
      ...previa, nomeArquivo: 'fatura-dezembro.csv', contaId: null, contaNome: null, dataSaldoInicial: null, cartaoId: 5,
      cartaoNome: 'Cartão Horizonte', fatura: { mes: '2026-12', fechamento: '2026-12-03', vencimento: '2026-12-10', situacao: 'ABERTA' },
      linhas: [
        linha({ linha: 6, data: '2026-11-21', descricao: 'Estorno de Loja Ficticia', valor: 15 }),
        linha({ linha: 5, data: '2026-11-20', descricao: 'IOF compra internacional', valor: -4.37 }),
        linha({ linha: 4, data: '2026-11-10', descricao: 'Pagamento recebido', valor: 265.2, situacao: 'FORA', motivo: 'PAGAMENTO_DA_FATURA',
          marcada: false }),
        linha({ linha: 3, data: '2026-11-05', descricao: 'Sapataria Passo Firme - Parcela 1/3', valor: -150, situacao: 'PROVAVEL', marcada: false,
          parcela: 1, parcelas: 3, descricaoDaCompra: 'Sapataria Passo Firme', parecido }),
        linha({ linha: 7, data: '2026-10-03', descricao: 'Fone Ficticio - Parcela 2/3', valor: -80, situacao: 'JA_IMPORTADA', marcada: false,
          parcela: 2, parcelas: 3, parecido: { ...parecido, descricao: 'Fone Fictício', manual: false } }),
        linha({ linha: 2, data: '2026-09-20', descricao: 'Curso Online Ficticio - Parcela 3/10', valor: -120, parcela: 3, parcelas: 10,
          descricaoDaCompra: 'Curso Online Ficticio' }),
      ],
    };
    const { elemento, atualizar, emitidas } = criar(daFatura, { categoriaId: 5, usarNasIguais: false });

    expect(textos(elemento, '.revisao__faixa-fora .revisao__nota')).toEqual(['pagamento da fatura, saldo, zero ou ilegível']);
    expect(textos(elemento, '.revisao__explica')).toEqual(['Compras positivas no arquivo viram despesas; créditos, estornos.']);
    // As peças da meta não têm espaço entre si: o desktop mostra o texto longo, e o celular, o curto.
    expect(textos(elemento, '.revisao__linha .revisao__meta')).toEqual([
      'NovaEstorno', 'NovaÀ vistaÀ vista', 'Nova3/10Cria a compra com as parcelas 3 a 10 (até julho de 2027)cria as parcelas 3 a 10',
      'Provável duplicada1/3Parece a parcela 1/3 de Sapatos de corrida, lançada à mão.lançada à mão']);
    expect(textos(elemento, '.revisao__linha .revisao__meta .flux-so-desktop')).toEqual(['À vista',
      'Cria a compra com as parcelas 3 a 10 (até julho de 2027)', 'Parece a parcela 1/3 de Sapatos de corrida, lançada à mão.']);
    expect(textos(elemento, '.revisao__resumo')).toEqual(['3 de 4 marcadas · a compra em 10x cria 8 parcelas']);
    expect(textos(elemento, '#revisao-fora .revisao__pilula')).toEqual(['Pagamento da fatura: registre pela conta']);

    botao(elemento, 'Já importadas 1').click();
    botao(elemento, 'Ficam de fora 1').click();
    atualizar();
    expect(textos(elemento, '.revisao__curta-nota')).toEqual(['· A parcela 2/3 de Fone Fictício já está no Flux']);
    expect(textos(elemento, '#revisao-fora .revisao__pilula')).toEqual(['Pagamento da fatura: registre pela conta']);
    expect(textos(elemento, '#revisao-fora .valor__texto')).toEqual(['R$ 265,20']);

    // A escolha à mão vai para as sugestões de regra com o cartão e a descrição sem "Parcela k/N".
    (elemento.querySelectorAll<HTMLButtonElement>('.revisao__categoria')[2]).click();
    atualizar();
    botao(elemento, 'Importar 3 lançamentos').click();
    expect(emitidas[0].aMao).toEqual([{ contaId: null, cartaoId: 5, descricaoBanco: 'Curso Online Ficticio', descricao: null, categoriaId: 5 }]);
  });

  it('o arquivo já importado em outro lugar avisa sem quebrar: na fatura, manda conferir o cartão (Fatia 05c)', () => {
    const { elemento } = criar({
      ...previa, nomeArquivo: 'extrato.csv', contaId: null, contaNome: null, dataSaldoInicial: null, cartaoId: 5,
      cartaoNome: 'Cartão Horizonte', fatura: { mes: '2026-12', fechamento: '2026-12-03', vencimento: '2026-12-10', situacao: 'ABERTA' },
      arquivoRepetido: { importadoEm: '2026-11-04T23:41:00Z', contaId: 1, cartaoId: null, contaNome: 'Banco Horizonte', mesmaConta: false },
    });
    expect(textos(elemento, '.flux-alerta__titulo')).toContain('Este arquivo já foi importado em 04/11/2026 às 20:41, em Banco Horizonte');
    expect(textos(elemento, '.flux-alerta__texto')).toContain('Confira se o cartão escolhido está certo.');
  });

  describe('a parcela já importada com outros centavos (Fatia 05c, "Corrigir ao importar")', () => {
    const fone = linha({ linha: 3, data: '2026-10-03', descricao: 'Fone Ficticio - Parcela 2/3', valor: -33.33, situacao: 'JA_IMPORTADA',
      marcada: false, parcela: 2, parcelas: 3, descricaoDaCompra: 'Fone Ficticio', valorNoFlux: -33.34,
      parecido: { descricao: 'Fone Fictício', data: '2026-10-03', manual: false, excluido: false, criadoEm: '2026-11-04T23:41:00Z',
        excluidoEm: null } });
    const daFatura: Previa = {
      ...previa, nomeArquivo: 'fatura-dezembro.csv', contaId: null, contaNome: null, dataSaldoInicial: null, cartaoId: 5,
      cartaoNome: 'Cartão Horizonte', fatura: { mes: '2026-12', fechamento: '2026-12-03', vencimento: '2026-12-10', situacao: 'ABERTA' },
      linhas: [fone, linha({ linha: 2, data: '2026-11-03', descricao: 'IOF ADICIONAL', valor: 0, situacao: 'FORA', motivo: 'VALOR_ZERO',
        marcada: false })],
    };

    it('sem nada novo, avisa, e o botão só corrige', () => {
      const { elemento, emitidas } = criar(daFatura);

      expect(textos(elemento, '.flux-alerta__titulo')).toEqual(['1 parcela já importada fica com o valor do banco']);
      expect(textos(elemento, '.flux-alerta__texto')).toEqual(['A parcela 2/3 de Fone Fictício: R$ 33,34 no Flux, R$ 33,33 no arquivo.',
        'Com o valor do arquivo, a fatura fica igual à do banco.']);
      expect(textos(elemento, '.estado-vazio__titulo')).toEqual(['Nada novo neste arquivo']);
      expect(textos(elemento, '.revisao__resumo')).toEqual(['1 parcela para corrigir. Nenhuma linha nova para importar.']);
      botao(elemento, 'Corrigir 1 parcela').click();
      expect(emitidas[0].escolhas).toEqual([{ linha: 3, categoriaId: null, descricao: null }]);
    });

    it('com linhas para importar, a correção vai junto; sem nenhuma marcada, o botão só corrige', () => {
      const { elemento, atualizar, emitidas } = criar({ ...daFatura, linhas: [linha({ linha: 4, descricao: 'Padaria Pao Quente', valor: -9.9 }),
        ...daFatura.linhas] });

      botao(elemento, 'Importar 1 lançamento').click();
      expect(emitidas[0].escolhas).toEqual([{ linha: 4, categoriaId: null, descricao: null }, { linha: 3, categoriaId: null, descricao: null }]);
      caixa(elemento, 'Importar Padaria Pao Quente de 05/11').click();
      atualizar();
      expect(botao(elemento, 'Corrigir 1 parcela').disabled).toBe(false);
    });
  });
});
