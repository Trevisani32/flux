import { describe, expect, it } from 'vitest';

import {
  dataDaDemo,
  introducaoDaDica,
  linhaDoExemplo,
  motivoDoConfirmar,
  motivoDoOrcamento,
  motivoDaProjecao,
  textoDaFaixa,
  textoDaFaixaCompacta,
  textoDoMenu,
} from './textos-da-demo';

describe('textos da demonstração', () => {
  const prefixo = 'Ambiente de demonstração — dados fictícios. Esta demo é só sua e será apagada ';
  const expira = '2026-12-03T18:40:00Z';

  it('a faixa diz amanhã ou hoje pelo dia de São Paulo', () => {
    expect(textoDaFaixa(expira, new Date('2026-12-02T18:40:00Z'))).toBe(`${prefixo}amanhã, quinta, 03/12, às 15:40.`);
    expect(textoDaFaixa(expira, new Date('2026-12-03T02:59:00Z'))).toBe(`${prefixo}amanhã, quinta, 03/12, às 15:40.`);
    expect(textoDaFaixa(expira, new Date('2026-12-03T03:00:00Z'))).toBe(`${prefixo}hoje, às 15:40.`);
    expect(textoDaFaixa(expira, new Date('2026-12-03T17:50:00Z'))).toBe(`${prefixo}hoje, às 15:40.`);
    expect(textoDaFaixa('2026-12-05T18:40:00Z', new Date('2026-12-02T18:40:00Z'))).toBe(`${prefixo}sábado, 05/12, às 15:40.`);
  });

  it('a faixa do celular, o menu e Minha conta', () => {
    expect(textoDaFaixaCompacta(expira)).toBe('Demonstração · dados fictícios · até 03/12, 15:40');
    expect(textoDoMenu('2027-01-01T02:30:00Z')).toBe('Demonstração até 31/12');
    expect(dataDaDemo('2026-12-02T18:40:00Z')).toBe('quarta, 02/12/2026, às 15:40');
  });

  it('a dica começa doze meses antes, no dia de São Paulo', () => {
    expect(introducaoDaDica('2026-12-02T18:40:00Z')).toBe('12 meses de dados fictícios, de dezembro de 2025 até hoje. Experimente:');
    expect(introducaoDaDica('2027-01-01T02:30:00Z')).toBe('12 meses de dados fictícios, de dezembro de 2025 até hoje. Experimente:');
    expect(introducaoDaDica('2027-01-01T03:30:00Z')).toBe('12 meses de dados fictícios, de janeiro de 2026 até hoje. Experimente:');
  });

  it('os motivos da dica, com e sem dado', () => {
    expect(motivoDoOrcamento('Delivery', '2026-12')).toBe('Delivery passou do limite em dezembro.');
    expect(motivoDoOrcamento(null, '2026-12')).toBe('Veja o gasto do mês contra os limites.');
    expect(motivoDoConfirmar('Conta de água Fictícia', '2026-11-29')).toBe('Conta de água Fictícia está atrasada desde 29/11.');
    expect(motivoDoConfirmar(null, null)).toBe('Confirme o que vence nos próximos dias.');
    expect(motivoDaProjecao('Banco Aurora', '2027-01-04')).toBe('Banco Aurora fica negativo em 04/01.');
    expect(motivoDaProjecao(null, null)).toBe('Veja o saldo previsto dos próximos meses.');
  });

  it('a linha de cada exemplo', () => {
    expect(linhaDoExemplo({
      formato: 'OFX', destinoNome: 'Banco Aurora', fatura: null, inicio: '2026-12-01', fim: '2026-12-02', linhas: 9,
    })).toBe('Banco Aurora · OFX · 01/12 a 02/12 · 9 linhas');
    expect(linhaDoExemplo({
      formato: 'CSV', destinoNome: 'Cartão Sol', fatura: '2026-12', inicio: '2026-11-08', fim: '2026-12-02', linhas: 14,
    })).toBe('Cartão Sol · CSV · fatura de dezembro · 14 linhas');
  });
});
