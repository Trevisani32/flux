import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';

import { OrcamentoService } from './orcamento.service';

describe('OrcamentoService', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('pede o mês, os limites, grava o mês inteiro e copia', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const servico = TestBed.inject(OrcamentoService);
    const http = TestBed.inject(HttpTestingController);
    servico.doMes(null).subscribe();
    const atual = http.expectOne('/api/orcamento');
    expect(atual.request.method).toBe('GET');
    expect(atual.request.params.keys()).toEqual([]);
    atual.flush({});
    servico.doMes('2026-11').subscribe();
    const mes = http.expectOne('/api/orcamento?mes=2026-11');
    expect(mes.request.method).toBe('GET');
    mes.flush({});
    servico.limites('2026-11').subscribe();
    const limites = http.expectOne('/api/orcamento/limites?mes=2026-11');
    expect(limites.request.method).toBe('GET');
    limites.flush({});
    servico.salvar('2026-11', [{ categoriaId: 3, limite: 2600 }]).subscribe();
    const salvar = http.expectOne('/api/orcamento/limites?mes=2026-11');
    expect(salvar.request.method).toBe('PUT');
    expect(salvar.request.body).toEqual({ limites: [{ categoriaId: 3, limite: 2600 }] });
    salvar.flush(null);
    servico.copiar('2026-12').subscribe();
    const copiar = http.expectOne('/api/orcamento/copia?mes=2026-12');
    expect(copiar.request.method).toBe('POST');
    expect(copiar.request.body).toBeNull();
    copiar.flush({});
  });
});
