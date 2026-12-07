import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { AuthService } from '../../../core/auth/auth.service';
import { ConfiguracaoService } from '../../../core/configuracao/configuracao.service';
import { Demo } from './demo';

describe('Demo', () => {
  function criar(opcoes: {
    ligada: boolean;
    autenticado?: boolean;
    entrar?: ReturnType<typeof vi.fn>;
  }): {
    elemento: HTMLElement;
    navegarPorUrl: ReturnType<typeof vi.spyOn>;
    navegar: ReturnType<typeof vi.spyOn>;
    entrar: ReturnType<typeof vi.fn>;
    garantir: ReturnType<typeof vi.fn>;
  } {
    const entrar = opcoes.entrar ?? vi.fn(() => of(undefined));
    const garantir = vi.fn(() => Promise.resolve({}));
    const auth = { autenticado: signal(opcoes.autenticado ?? false), entrarComoDemo: entrar };
    TestBed.configureTestingModule({
      imports: [Demo],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        { provide: ConfiguracaoService, useValue: { garantir, demo: signal(opcoes.ligada) } },
      ],
    });
    const router = TestBed.inject(Router);
    const navegarPorUrl = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Demo);
    fixture.detectChanges();
    return { elemento: fixture.nativeElement as HTMLElement, navegarPorUrl, navegar, entrar, garantir };
  }

  it('sem a demo ligada, volta ao Entrar sem criar', async () => {
    const { navegarPorUrl, entrar, garantir } = criar({ ligada: false });
    await Promise.resolve();
    expect(garantir).toHaveBeenCalledOnce();
    expect(navegarPorUrl).toHaveBeenCalledExactlyOnceWith('/entrar', { replaceUrl: true });
    expect(entrar).not.toHaveBeenCalled();
  });

  it('com sessão, vai ao Início sem criar outra', async () => {
    const { navegarPorUrl, entrar, garantir } = criar({ ligada: true, autenticado: true });
    await Promise.resolve();
    expect(garantir).toHaveBeenCalledOnce();
    expect(navegarPorUrl).toHaveBeenCalledExactlyOnceWith('/', { replaceUrl: true });
    expect(entrar).not.toHaveBeenCalled();
  });

  it('cria a demo, mostra o preparo e vai ao Início', async () => {
    const resposta = new Subject<void>();
    const entrar = vi.fn(() => resposta);
    const { elemento, navegarPorUrl } = criar({ ligada: true, entrar });
    await Promise.resolve();
    expect(entrar).toHaveBeenCalledOnce();
    expect(navegarPorUrl).not.toHaveBeenCalled();
    expect(elemento.querySelector('h1')?.textContent).toBe('Preparando a sua demonstração…');
    expect(elemento.querySelector('[role="status"]')?.textContent).toBe('Criando 12 meses de dados fictícios. Leva um ou dois segundos.');
    expect(Array.from(elemento.querySelectorAll('.flux-status__texto')).at(-1)?.textContent?.replace(/\s+/g, ' ').trim())
      .toBe('Ao continuar, você aceita os Termos de uso e a Política de privacidade.');
    const termos = elemento.querySelector<HTMLAnchorElement>('a[href="/termos-de-uso"]')!;
    const privacidade = elemento.querySelector<HTMLAnchorElement>('a[href="/privacidade"]')!;
    expect(termos.getAttribute('target')).toBe('_blank');
    expect(termos.getAttribute('rel')).toBe('noopener');
    expect(privacidade.getAttribute('target')).toBe('_blank');
    expect(privacidade.getAttribute('rel')).toBe('noopener');
    resposta.next();
    expect(navegarPorUrl).toHaveBeenCalledExactlyOnceWith('/', { replaceUrl: true });
  });

  it('429, 503 e outro erro voltam ao Entrar com o estado', async () => {
    for (const [status, demo] of [[429, 'limite'], [503, 'cheia'], [500, 'falha']] as const) {
      TestBed.resetTestingModule();
      const { navegar, navegarPorUrl } = criar({
        ligada: true,
        entrar: vi.fn(() => throwError(() => new HttpErrorResponse({ status }))),
      });
      await Promise.resolve();
      expect(navegar).toHaveBeenCalledExactlyOnceWith(['/entrar'], { replaceUrl: true, state: { demo } });
      expect(navegarPorUrl).not.toHaveBeenCalled();
    }
  });
});
