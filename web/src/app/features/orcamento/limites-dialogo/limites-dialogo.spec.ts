import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { LIMITES_DE_NOVEMBRO } from '../dados-de-teste';
import { OrcamentoService } from '../orcamento.service';
import { LimitesDialogo } from './limites-dialogo';

describe('LimitesDialogo', () => {
  const servico = { limites: vi.fn(), salvar: vi.fn() };
  const referencia = { close: vi.fn() };

  beforeEach(() => {
    servico.limites.mockReset();
    servico.salvar.mockReset();
    referencia.close.mockReset();
    servico.limites.mockReturnValue(of(LIMITES_DE_NOVEMBRO));
    servico.salvar.mockReturnValue(of(undefined));
  });

  function criar() {
    TestBed.configureTestingModule({
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: { mes: '2026-11', hoje: '2026-11-25' } },
        { provide: MatDialogRef, useValue: referencia },
        { provide: OrcamentoService, useValue: servico },
      ],
    });
    const fixture = TestBed.createComponent(LimitesDialogo);
    fixture.detectChanges();
    return fixture;
  }

  function preencher(elemento: HTMLElement, id: number, valor: string): void {
    const campo = elemento.querySelector<HTMLInputElement>(`#limite-${id}`)!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
  }

  it('lista as categorias com a dica do mês anterior e o campo com rótulo', () => {
    const fixture = criar();
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('h2')?.textContent).toBe('Limites de novembro');
    expect(Array.from(elemento.querySelectorAll('.limites__tabela tr td:first-child')).map((celula) => celula.textContent?.trim()))
      .toEqual(['Moradia', 'Alimentação', 'Mercado', 'Restaurante', 'Delivery', 'Transporte', 'Outras despesas']);
    expect(Array.from(elemento.querySelectorAll('tr.limites__sub td:first-child')).map((celula) => celula.textContent?.trim()))
      .toEqual(['Mercado', 'Restaurante', 'Delivery']);
    expect(Array.from(elemento.querySelectorAll('.limites__dica')).map((celula) => celula.textContent?.trim()))
      .toEqual([
        'outubro R$\u00a02.455,30',
        'outubro R$\u00a01.390,10',
        'outubro R$\u00a0860,40',
        'outubro R$\u00a0330,00',
        'outubro R$\u00a0199,70',
        'outubro R$\u00a0805,60',
        'outubro R$\u00a085,00',
      ]);
    expect(Array.from(elemento.querySelectorAll<HTMLInputElement>('input')).map((campo) => campo.value))
      .toEqual(['2.600,00', '1.500,00', '', '', '200,00', '800,00', '']);
    const rotulos = Array.from(elemento.querySelectorAll<HTMLLabelElement>('label[for]'));
    expect(rotulos.map((rotulo) => [rotulo.textContent?.trim(), rotulo.htmlFor])).toEqual([
      ['Limite de Moradia', 'limite-2'],
      ['Limite de Alimentação', 'limite-1'],
      ['Limite de Mercado', 'limite-12'],
      ['Limite de Restaurante', 'limite-13'],
      ['Limite de Delivery', 'limite-11'],
      ['Limite de Transporte', 'limite-9'],
      ['Limite de Outras despesas', 'limite-14'],
    ]);
    expect(Array.from(elemento.querySelectorAll<HTMLInputElement>('input')).map((campo) => campo.placeholder))
      .toEqual(['sem limite', 'sem limite', 'sem limite', 'sem limite', 'sem limite', 'sem limite', 'sem limite']);
  });

  it('salvar manda o mês inteiro, sem os vazios, e fecha com true', () => {
    const fixture = criar();
    const elemento = fixture.nativeElement as HTMLElement;
    preencher(elemento, 2, '2.700,50');
    preencher(elemento, 11, '');
    preencher(elemento, 14, '90');
    fixture.detectChanges();
    elemento.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    expect(servico.salvar).toHaveBeenCalledWith('2026-11', [
      { categoriaId: 2, limite: 2700.5 },
      { categoriaId: 1, limite: 1500 },
      { categoriaId: 9, limite: 800 },
      { categoriaId: 14, limite: 90 },
    ]);
    expect(referencia.close).toHaveBeenCalledWith(true);
  });

  it('confere cada campo antes de mandar', () => {
    const fixture = criar();
    const elemento = fixture.nativeElement as HTMLElement;
    preencher(elemento, 2, '0');
    preencher(elemento, 1, '1,234');
    preencher(elemento, 9, 'abc');
    elemento.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();
    expect(Array.from(elemento.querySelectorAll('.limites__erro')).map((erro) => erro.textContent?.trim()))
      .toEqual(['O limite precisa ser maior que zero.', 'Use no máximo 2 casas decimais.', 'Digite um valor como 1.234,56.']);
    expect(servico.salvar).not.toHaveBeenCalled();
  });

  it('o erro da API aparece no diálogo', () => {
    const fixture = criar();
    const elemento = fixture.nativeElement as HTMLElement;
    servico.salvar.mockReturnValueOnce(throwError(() => new HttpErrorResponse({
      status: 422,
      error: { detail: 'Escolha uma categoria ativa.' },
    })));
    elemento.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();
    expect(elemento.querySelector('.flux-alerta__titulo')?.textContent).toBe('Escolha uma categoria ativa.');
    expect(referencia.close).not.toHaveBeenCalled();
    servico.salvar.mockReturnValueOnce(throwError(() => new HttpErrorResponse({
      status: 400,
      error: { campos: [{ campo: 'limites[0].limite', mensagem: 'O limite precisa ser maior que zero.' }] },
    })));
    elemento.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();
    expect(elemento.querySelector('.flux-alerta__titulo')?.textContent).toBe('O limite precisa ser maior que zero.');
  });
});
