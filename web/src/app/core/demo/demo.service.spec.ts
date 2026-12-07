import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { DemoService, ExemploDaDemo } from './demo.service';

describe('DemoService', () => {
  const ofx: ExemploDaDemo = {
    nome: 'extrato-aurora-dezembro.ofx', formato: 'OFX', destino: 'CONTA', contaId: 1, cartaoId: null,
    destinoNome: 'Banco Aurora', fatura: null, inicio: '2026-12-01', fim: '2026-12-02', linhas: 9,
  };
  const csv: ExemploDaDemo = {
    nome: 'fatura-sol-dezembro.csv', formato: 'CSV', destino: 'CARTAO', contaId: null, cartaoId: 2,
    destinoNome: 'Cartão Sol', fatura: '2026-12', inicio: '2026-11-08', fim: '2026-12-02', linhas: 14,
  };
  let http: HttpTestingController;

  afterEach(() => http.verify());

  function criar(): DemoService {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(DemoService);
  }

  it('exemplos pede a lista da demo', () => {
    const recebido: ExemploDaDemo[][] = [];
    criar().exemplos().subscribe((exemplos) => recebido.push([...exemplos]));
    const pedido = http.expectOne({ method: 'GET', url: '/api/demo/exemplos' });
    pedido.flush([ofx, csv]);
    expect(recebido).toEqual([[ofx, csv]]);
  });

  it('arquivo pede o nome codificado, como blob', () => {
    let recebido: Blob | null = null;
    criar().arquivo('fatura sol.csv').subscribe((arquivo) => recebido = arquivo);
    const pedido = http.expectOne({ method: 'GET', url: '/api/demo/exemplos/fatura%20sol.csv' });
    expect(pedido.request.responseType).toBe('blob');
    const arquivo = new Blob(['conteúdo'], { type: 'text/csv' });
    pedido.flush(arquivo);
    expect(recebido).toBe(arquivo);
  });
});
