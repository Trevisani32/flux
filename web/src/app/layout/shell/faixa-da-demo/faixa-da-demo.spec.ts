import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { AGORA } from '../../../core/tempo/agora';
import { FaixaDaDemo } from './faixa-da-demo';

describe('FaixaDaDemo', () => {
  afterEach(() => vi.useRealTimers());

  const faixaAmanha = 'Ambiente de demonstração — dados fictícios. Esta demo é só sua e será apagada '
    + 'amanhã, quinta, 03/12, às 15:40.Criar minha conta';

  it('no desktop, o texto do dia, o botão e a virada da meia-noite', () => {
    vi.useFakeTimers();
    let agora = new Date('2026-12-02T18:40:00Z');
    TestBed.configureTestingModule({
      imports: [FaixaDaDemo],
      providers: [{ provide: AGORA, useValue: () => agora }],
    });
    const fixture = TestBed.createComponent(FaixaDaDemo);
    fixture.componentRef.setInput('expiraEm', '2026-12-03T18:40:00Z');
    fixture.componentRef.setInput('desktop', true);
    fixture.componentRef.setInput('criarConta', true);
    const criar = vi.fn();
    fixture.componentInstance.criar.subscribe(criar);
    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('section')?.getAttribute('aria-label')).toBe('Aviso da demonstração');
    expect(elemento.querySelector('section')?.textContent?.trim()).toBe(faixaAmanha);
    const botao = elemento.querySelector<HTMLButtonElement>('button');
    expect(botao?.textContent?.trim()).toBe('Criar minha conta');
    botao?.click();
    expect(criar).toHaveBeenCalledTimes(1);
    agora = new Date('2026-12-03T03:00:30Z');
    vi.advanceTimersByTime(60_000);
    fixture.detectChanges();
    expect(elemento.querySelector('.faixa-da-demo__texto')?.textContent)
      .toBe('Ambiente de demonstração — dados fictícios. Esta demo é só sua e será apagada hoje, às 15:40.');
    fixture.componentRef.setInput('criarConta', false);
    fixture.detectChanges();
    expect(elemento.querySelector('button')).toBeNull();
  });

  it('no celular, o texto curto e nenhum botão', () => {
    TestBed.configureTestingModule({
      imports: [FaixaDaDemo],
      providers: [{ provide: AGORA, useValue: () => new Date('2026-12-02T18:40:00Z') }],
    });
    const fixture = TestBed.createComponent(FaixaDaDemo);
    fixture.componentRef.setInput('expiraEm', '2026-12-03T18:40:00Z');
    fixture.componentRef.setInput('desktop', false);
    fixture.componentRef.setInput('criarConta', true);
    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('section')?.textContent?.trim()).toBe('Demonstração · dados fictícios · até 03/12, 15:40');
    expect(elemento.querySelector('button')).toBeNull();
  });
});
