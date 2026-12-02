import { describe, expect, it } from 'vitest';

import { CandidataDaLinha, LinhaDaPrevia, Parecido, PrevistoConfirmado } from './importacao.service';
import {
  chaveDaOcorrencia, fraseDaConfirmacaoAMao, fraseDosPrevistos, ligacoesAoMarcar, ligacoesSugeridas, textoDaCandidata,
  textoDasLigadas,
} from './ligacoes';

function candidata(parcial: Partial<CandidataDaLinha>): CandidataDaLinha {
  return {
    recorrenciaId: 1,
    periodo: '2026-11-01',
    data: '2026-11-26',
    descricao: 'Internet Fictícia',
    valor: -119.9,
    valorVaria: false,
    atrasada: false,
    categoriaId: 4,
    ...parcial,
  };
}

function linha(parcial: Partial<LinhaDaPrevia>): LinhaDaPrevia {
  return {
    linha: 1,
    data: '2026-11-25',
    descricao: 'DEB AUT NETFIBRA 26',
    valor: -119.9,
    situacao: 'NOVA',
    motivo: null,
    marcada: true,
    futuro: false,
    erro: null,
    parecido: null,
    sugestao: null,
    ...parcial,
  };
}

function parecido(parcial: Partial<Parecido>): Parecido {
  return {
    descricao: 'Aluguel Fictício',
    data: '2026-11-01',
    manual: true,
    excluido: false,
    criadoEm: '2026-11-01T12:00:00Z',
    excluidoEm: null,
    recorrencia: { recorrenciaId: 7, descricao: 'Aluguel Fictício', frequencia: 'MENSAL', periodo: '2026-11-01' },
    ...parcial,
  };
}

const previsto = (descricao: string, data: string): PrevistoConfirmado => ({ recorrenciaId: 1, periodo: '2026-11-01', descricao, data });

describe('ligações da importação', () => {
  it('a opção do seletor Ligar a', () => {
    expect([
      textoDaCandidata(candidata({}), '2026-11-25'),
      textoDaCandidata(candidata({
        descricao: 'Conta de água Fictícia', data: '2026-11-20', valor: -96.4, valorVaria: true, atrasada: true,
      }), '2026-11-25'),
      textoDaCandidata(candidata({ descricao: 'Aluguel Fictício', data: '2026-11-25', valor: -1850 }), '2026-11-25'),
      textoDaCandidata(candidata({ descricao: 'Salário Fictício', data: '2027-01-05', valor: 8200 }), '2026-12-31'),
    ]).toEqual([
      'Internet Fictícia · qui, 26/11 · −R$\u00a0119,90',
      'Conta de água Fictícia · atrasada, 20/11 · ≈ −R$\u00a096,40',
      'Aluguel Fictício · qua, 25/11 · −R$\u00a01.850,00',
      'Salário Fictício · ter, 05/01/2027 · +R$\u00a08.200,00',
    ]);
  });

  it('a ligação sugerida e marcar de novo', () => {
    expect([...ligacoesSugeridas([
      linha({ linha: 1, ligacao: { recorrenciaId: 1, periodo: '2026-11-01' } }),
      linha({ linha: 2, ligacao: null }),
      linha({ linha: 3, ligacao: { recorrenciaId: 16, periodo: '2026-11-01' } }),
    ])]).toEqual([[1, '1:2026-11-01'], [3, '16:2026-11-01']]);
    expect([...ligacoesAoMarcar(new Map([[1, 'a'], [2, 'b'], [3, 'a']]), new Set([2]), new Set([1, 2, 3]), [1, 2, 3])])
      .toEqual([[1, 'a'], [2, 'b']]);
    expect([...ligacoesAoMarcar(new Map([[1, 'a'], [2, 'b'], [3, 'a']]), new Set([3]), new Set([1, 3]), [1, 2, 3])])
      .toEqual([[2, 'b'], [3, 'a']]);
    expect([...ligacoesAoMarcar(new Map([[1, 'a']]), new Set([1]), new Set(), [1])]).toEqual([[1, 'a']]);
  });

  it('a provável da confirmação à mão', () => {
    expect([
      fraseDaConfirmacaoAMao(parecido({}), '2026-11-25'),
      fraseDaConfirmacaoAMao(parecido({ data: '2025-12-02', recorrencia: {
        recorrenciaId: 7, descricao: 'Aluguel Fictício', frequencia: 'MENSAL', periodo: '2025-12-01',
      } }), '2026-01-10'),
      fraseDaConfirmacaoAMao(parecido({ descricao: 'Diarista Fictícia', data: '2026-11-24', recorrencia: {
        recorrenciaId: 2, descricao: 'Diarista Fictícia', frequencia: 'SEMANAL', periodo: '2026-11-23',
      } }), '2026-11-25'),
      fraseDaConfirmacaoAMao(parecido({ descricao: 'IPVA Fictício', data: '2026-01-15', recorrencia: {
        recorrenciaId: 9, descricao: 'IPVA Fictício', frequencia: 'ANUAL', periodo: '2026-01-01',
      } }), '2026-11-25'),
      fraseDaConfirmacaoAMao(parecido({ recorrencia: null }), '2026-11-25'),
    ]).toEqual([
      'Parece Aluguel Fictício de novembro, confirmado à mão em 01/11.',
      'Parece Aluguel Fictício de dezembro de 2025, confirmado à mão em 02/12/2025.',
      'Parece Diarista Fictícia da semana de 23/11, confirmado à mão em 24/11.',
      'Parece IPVA Fictício de 2026, confirmado à mão em 15/01.',
      null,
    ]);
  });

  it('a barra e o resultado', () => {
    expect([textoDasLigadas(0), textoDasLigadas(1), textoDasLigadas(3)]).toEqual([null, '1 ligada a previsto', '3 ligadas a previstos']);
    expect(fraseDosPrevistos([], '2026-11-25')).toBeNull();
    expect(fraseDosPrevistos([previsto('Internet Fictícia', '2026-11-26')], '2026-11-25')).toEqual({
      titulo: '1 previsto confirmado pela importação:',
      lista: 'Internet Fictícia (26/11).',
      nota: 'Desfazer a importação devolve o previsto.',
    });
    expect(fraseDosPrevistos([
      previsto('Internet Fictícia', '2026-11-26'),
      previsto('Diarista Fictícia', '2026-11-27'),
      previsto('Conta de água Fictícia', '2026-11-20'),
    ], '2026-11-25')).toEqual({
      titulo: '3 previstos confirmados pela importação:',
      lista: 'Internet Fictícia (26/11), Diarista Fictícia (27/11) e Conta de água Fictícia (20/11).',
      nota: 'Desfazer a importação devolve os 3 previstos.',
    });
    expect(fraseDosPrevistos([previsto('Salário Fictício', '2027-01-05')], '2026-12-31')?.lista).toBe('Salário Fictício (05/01/2027).');
    expect(chaveDaOcorrencia({ recorrenciaId: 12, periodo: '2026-11-01' })).toBe('12:2026-11-01');
  });
});
