import { describe, expect, it } from 'vitest';

import { DEZEMBRO_VAZIO, NOVEMBRO } from './dados-de-teste';
import {
  avisoDaCopia,
  avisoDoMesPassado,
  barraDoLimite,
  dicaDoMesAnterior,
  estadoDoLimite,
  linhaDoInicio,
  mesNaFrase,
  nomeDaLinha,
  notaDeFora,
  notaDoResumo,
  quantidadeDeLimites,
  saldoDoResumo,
  semLimiteProprio,
  textoDaCopia,
  textoDoPercentual,
  tituloDosLimites,
  vazioDoMes,
  previstoDoLimite,
} from './apresentacao';

describe('apresentacao do orçamento', () => {
  it('o percentual, a quantidade de limites e o mês numa frase', () => {
    expect([95.4, 100, 0, 1234.5].map(textoDoPercentual)).toEqual(['95,4%', '100,0%', '0,0%', '1.234,5%']);
    expect([1, 9, 1200].map(quantidadeDeLimites)).toEqual(['1 limite', '9 limites', '1.200 limites']);
    expect([
      mesNaFrase('2026-11', '2026-11-25'),
      mesNaFrase('2027-01', '2026-12-10'),
      mesNaFrase('2025-12', '2026-01-05'),
    ]).toEqual(['novembro', 'janeiro de 2027', 'dezembro de 2025']);
  });

  it('o estado do limite', () => {
    expect([
      estadoDoLimite({ nivel: 'PASSOU', sobra: 0, passou: 142.35 }, false),
      estadoDoLimite({ nivel: 'PERTO', sobra: 120, passou: 0 }, false),
      estadoDoLimite({ nivel: 'PERTO', sobra: 12.22, passou: 0 }, true),
      estadoDoLimite({ nivel: 'DENTRO', sobra: 186, passou: 0 }, false),
      estadoDoLimite({ nivel: 'DENTRO', sobra: 500, passou: 0 }, true),
      estadoDoLimite({ nivel: 'PASSOU', sobra: 0, passou: 0 }, false),
      estadoDoLimite({ nivel: 'PASSOU', sobra: 0.5, passou: 0 }, false),
      estadoDoLimite({ nivel: 'PASSOU', sobra: 0.5, passou: 0 }, true),
      estadoDoLimite({ nivel: null, sobra: null, passou: null }, false),
    ]).toEqual([
      'Passou R$\u00a0142,35',
      'Perto do limite · sobram R$\u00a0120,00',
      'Perto do limite · sobraram R$\u00a012,22',
      'Sobram R$\u00a0186,00',
      'Sobraram R$\u00a0500,00',
      'No limite',
      'No limite · sobram R$\u00a00,50',
      'No limite · sobraram R$\u00a00,50',
      null,
    ]);
    expect(nomeDaLinha({ nome: 'Delivery', nomeDaPrincipal: null })).toBe('Delivery');
    expect(nomeDaLinha({ nome: 'Delivery', nomeDaPrincipal: 'Alimentação' })).toBe('Alimentação › Delivery');
    expect([semLimiteProprio(0), semLimiteProprio(406.2)]).toEqual([
      'sem limite próprio',
      'sem limite próprio · + R$\u00a0406,20 previsto',
    ]);
    expect([
      previstoDoLimite(586.2, 466.2),
      previstoDoLimite(99.9, null),
      previstoDoLimite(0, null),
    ]).toEqual([
      '+ R$\u00a0586,20 previsto · Com o previsto, passa R$\u00a0466,20.',
      '+ R$\u00a099,90 previsto',
      null,
    ]);
  });

  it('o resumo no desktop e no celular', () => {
    expect(saldoDoResumo(NOVEMBRO.resumo!, false)).toEqual({ rotulo: 'Sobram', valor: 331.65, nota: '95,4% usado' });
    expect(saldoDoResumo(NOVEMBRO.resumo!, true)).toEqual({ rotulo: 'Sobraram', valor: 331.65, nota: '95,4% usado' });
    expect(saldoDoResumo({ ...NOVEMBRO.resumo!, percentual: 101.7, nivel: 'PASSOU', passou: 120 }, false))
      .toEqual({ rotulo: 'Passou', valor: 120, nota: '101,7% usado' });
    expect([
      notaDoResumo(NOVEMBRO.resumo!, false),
      notaDoResumo(NOVEMBRO.resumo!, true),
      notaDoResumo({
        ...NOVEMBRO.resumo!,
        percentual: 1.4,
        previsto: 4508,
        passaComPrevisto: null,
        nivel: 'DENTRO',
      }, false),
      notaDoResumo({ ...NOVEMBRO.resumo!, percentual: 1.4, previsto: 4508, passaComPrevisto: null, nivel: 'DENTRO' }, true),
      notaDoResumo({ ...NOVEMBRO.resumo!, percentual: 1.4, previsto: 0, passaComPrevisto: null, nivel: 'DENTRO' }, false),
      notaDoResumo({ ...NOVEMBRO.resumo!, percentual: 1.4, previsto: 0, passaComPrevisto: null, nivel: 'DENTRO' }, true),
      notaDoResumo({ ...NOVEMBRO.resumo!, percentual: 104.1, previsto: 0, passaComPrevisto: null, nivel: 'PASSOU', passou: 300 }, false),
      notaDoResumo({
        ...NOVEMBRO.resumo!,
        percentual: 100,
        previsto: 0,
        passaComPrevisto: null,
        nivel: 'PASSOU',
        sobra: 0.5,
        passou: 0,
      }, false),
    ]).toEqual([
      'Perto do limite · com o previsto (R$\u00a0686,10), passa R$\u00a0354,45.',
      '95,4% · com o previsto, passa R$\u00a0354,45.',
      '+ R$\u00a04.508,00 previsto',
      '1,4% · + R$\u00a04.508,00 previsto',
      null,
      '1,4%',
      'Passou do limite',
      'No limite',
    ]);
  });

  it('a linha do Início', () => {
    expect([
      linhaDoInicio(NOVEMBRO.resumo!, false),
      linhaDoInicio(NOVEMBRO.resumo!, true),
      linhaDoInicio({ ...NOVEMBRO.resumo!, acima: 0 }, false),
      linhaDoInicio({ ...NOVEMBRO.resumo!, acima: 0 }, true),
      linhaDoInicio({ ...NOVEMBRO.resumo!, perto: 0, acima: 1 }, false),
      linhaDoInicio({ ...NOVEMBRO.resumo!, gasto: 100, perto: 0, acima: 0 }, false),
    ]).toEqual([
      { destaque: 'R$\u00a06.918,35', resto: ' de R$\u00a07.250,00 · 4 perto do limite e 2 acima' },
      { destaque: '95,4%', resto: ' de R$\u00a07.250,00 · 2 acima' },
      { destaque: 'R$\u00a06.918,35', resto: ' de R$\u00a07.250,00 · 4 perto do limite' },
      { destaque: '95,4%', resto: ' de R$\u00a07.250,00' },
      { destaque: 'R$\u00a06.918,35', resto: ' de R$\u00a07.250,00 · 1 acima' },
      { destaque: 'R$\u00a0100,00', resto: ' de R$\u00a07.250,00' },
    ]);
  });

  it('a cópia, o mês vazio e o mês que já passou', () => {
    expect(textoDaCopia({ mes: '2026-11', limites: 9, orcado: 7250, arquivadas: 0 }, '2026-11-25')).toEqual({
      completo: 'Copiar de novembro (9 limites, R$\u00a07.250,00)',
      curto: 'Copiar de novembro',
      nota: '9 limites, R$\u00a07.250,00',
    });
    expect(textoDaCopia({ mes: '2026-12', limites: 1, orcado: 300, arquivadas: 2 }, '2026-12-10').completo)
      .toBe('Copiar de dezembro (1 limite, R$\u00a0300,00)');
    expect([
      avisoDaCopia('2026-12', { de: '2026-11', limites: 9, arquivadas: 1 }, '2026-11-25'),
      avisoDaCopia('2026-12', { de: '2026-11', limites: 9, arquivadas: 0 }, '2026-11-25'),
      avisoDaCopia('2027-01', { de: '2026-12', limites: 8, arquivadas: 2 }, '2026-12-10'),
      avisoDoMesPassado('2026-10', '2026-11-25'),
      avisoDoMesPassado('2025-12', '2026-01-10'),
    ]).toEqual([
      'Orçamento de dezembro copiado de novembro: 9 limites. 1 categoria arquivada ficou fora.',
      'Orçamento de dezembro copiado de novembro: 9 limites.',
      'Orçamento de janeiro de 2027 copiado de dezembro: 8 limites. 2 categorias arquivadas ficaram fora.',
      'Outubro já passou: os limites ficam como foram.',
      'Dezembro de 2025 já passou: os limites ficam como foram.',
    ]);
    expect([
      vazioDoMes('2026-12', true, DEZEMBRO_VAZIO.copia, '2026-11-25'),
      vazioDoMes('2026-12', true, null, '2026-11-25'),
      vazioDoMes('2026-10', false, null, '2026-11-25'),
    ]).toEqual([
      { titulo: 'Sem orçamento em dezembro', texto: 'Copie os limites de novembro ou defina novos.' },
      { titulo: 'Sem orçamento em dezembro', texto: 'Defina os limites de gasto do mês.' },
      { titulo: 'Sem orçamento em outubro', texto: null },
    ]);
  });

  it('fora do orçamento, o diálogo e a barra', () => {
    expect(notaDeFora(7268.35, '2026-11', '2026-11-25'))
      .toBe('Gasto orçado + fora do orçamento = R$\u00a07.268,35, as despesas de novembro em Relatórios.');
    expect([
      tituloDosLimites('2026-11', '2026-11-25'),
      tituloDosLimites('2027-01', '2026-12-10'),
      dicaDoMesAnterior('2026-10', 2455.3, '2026-11-25'),
      barraDoLimite(500, 250, 1000),
      barraDoLimite(750, 500, 1000),
      barraDoLimite(1500, 100, 1000),
      barraDoLimite(0, 0, 1000),
    ]).toEqual([
      'Limites de novembro',
      'Limites de janeiro de 2027',
      'outubro R$\u00a02.455,30',
      { gasto: 50, previsto: 25 },
      { gasto: 75, previsto: 25 },
      { gasto: 100, previsto: 0 },
      { gasto: 0, previsto: 0 },
    ]);
  });
});
