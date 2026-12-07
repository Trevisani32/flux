import { BreakpointObserver } from '@angular/cdk/layout';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter, Router } from '@angular/router';
import { Subject, of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { AuthService } from '../../core/auth/auth.service';
import { Usuario } from '../../core/auth/sessao';
import { ConfiguracaoService } from '../../core/configuracao/configuracao.service';
import { ConfirmacaoDialogo, DadosDaConfirmacao } from '../../shared/confirmacao/confirmacao-dialogo';
import { Shell } from './shell';

describe('Shell', () => {
  function criar(matches: boolean): {
    componente: Shell;
    fixture: ReturnType<typeof TestBed.createComponent<Shell>>;
    auth: {
      usuario: ReturnType<typeof signal<Usuario | null>>;
      sair: ReturnType<typeof vi.fn>;
      demo: ReturnType<typeof signal<Usuario['demo']>>;
      encerrarDemo: ReturnType<typeof vi.fn>;
    };
    navegar: ReturnType<typeof vi.spyOn>;
    navegarComEstado: ReturnType<typeof vi.spyOn>;
    dialogo: { open: ReturnType<typeof vi.fn> };
    configuracao: { cadastroPublico: ReturnType<typeof signal<boolean>> };
  } {
    const auth = {
      usuario: signal<Usuario | null>({ id: 1, nome: 'Dev', email: 'dev@flux.local', demo: null }),
      sair: vi.fn(() => of(undefined)),
      demo: signal<Usuario['demo']>(null),
      encerrarDemo: vi.fn(() => of(undefined)),
    };
    const dialogo = { open: vi.fn(() => ({ afterClosed: () => of(undefined) })) };
    const configuracao = { cadastroPublico: signal(false) };
    TestBed.configureTestingModule({
      imports: [Shell],
      providers: [
        provideRouter([]),
        { provide: BreakpointObserver, useValue: { observe: () => of({ matches, breakpoints: {} }) } },
        { provide: AuthService, useValue: auth },
        { provide: ConfiguracaoService, useValue: configuracao },
        { provide: MatDialog, useValue: dialogo },
      ],
    });
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const navegarComEstado = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Shell);
    fixture.detectChanges();
    return { componente: fixture.componentInstance, fixture, auth, navegar, navegarComEstado, dialogo, configuracao };
  }

  it('mostra a lateral fixa no desktop', () => {
    const { fixture } = criar(true);
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('[aria-label="Abrir menu"]')).toBeNull();
    expect(elemento.querySelector('.usuario__email')?.textContent).toBe('dev@flux.local');
    expect(elemento.querySelector('#menu-principal')).not.toBeNull();
  });

  it('abre a gaveta no celular', async () => {
    const { fixture } = criar(false);
    const elemento = fixture.nativeElement as HTMLElement;
    const abrir = elemento.querySelector<HTMLButtonElement>('[aria-label="Abrir menu"]');
    expect(abrir?.getAttribute('aria-expanded')).toBe('false');
    expect(abrir?.getAttribute('aria-controls')).toBe('menu-principal');
    abrir?.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(abrir?.getAttribute('aria-expanded')).toBe('true');
    expect(elemento.querySelector('.usuario__email')).toBeNull();
  });

  it('sai e navega para entrar', () => {
    const { componente, auth, navegar } = criar(true);
    componente.sair();
    expect(auth.sair).toHaveBeenCalledOnce();
    expect(navegar).toHaveBeenCalledWith('/entrar');
  });

  it('na demo, a faixa, o botão do usuário e Encerrar no lugar de Sair', () => {
    const { fixture, auth, configuracao } = criar(true);
    const elemento = fixture.nativeElement as HTMLElement;
    expect(elemento.querySelector('app-faixa-da-demo')).toBeNull();
    expect(elemento.querySelector('.usuario__email')?.textContent).toBe('dev@flux.local');
    auth.usuario.set({
      id: 7,
      nome: 'Visitante',
      email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
      demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
    });
    auth.demo.set({ criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' });
    fixture.detectChanges();
    expect(elemento.querySelector('app-faixa-da-demo')).not.toBeNull();
    expect(elemento.querySelector('.usuario__nome')?.textContent).toBe('Visitante');
    expect(elemento.querySelector('.usuario__email')?.textContent).toBe('Demonstração até 03/12');
    expect(elemento.querySelectorAll('app-faixa-da-demo button')).toHaveLength(0);
    configuracao.cadastroPublico.set(true);
    fixture.detectChanges();
    expect(Array.from(elemento.querySelectorAll('app-faixa-da-demo button')).map((botao) => botao.textContent?.trim()))
      .toEqual(['Criar minha conta']);
    (elemento.querySelector('.usuario') as HTMLButtonElement).click();
    TestBed.tick();
    const menu = document.querySelector('.mat-mdc-menu-panel') as HTMLElement;
    expect(Array.from(menu.querySelectorAll('.mat-mdc-menu-item')).map((item) => item.textContent?.trim()))
      .toEqual(['Minha conta', 'Encerrar a demonstração']);
    auth.demo.set(null);
    fixture.detectChanges();
    expect(elemento.querySelector('app-faixa-da-demo')).toBeNull();
  });

  it('encerrar pede a confirmação e, confirmado, vai ao Entrar com o aviso', () => {
    const resposta = new Subject<boolean | undefined>();
    const confirmada = new Subject<boolean | undefined>();
    const { fixture, auth, dialogo, navegarComEstado } = criar(true);
    auth.demo.set({ criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' });
    auth.encerrarDemo = vi.fn(() => of(undefined));
    dialogo.open.mockReturnValueOnce({ afterClosed: () => resposta });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => confirmada });
    const elemento = fixture.nativeElement as HTMLElement;
    const usuario = elemento.querySelector<HTMLButtonElement>('.usuario')!;
    usuario.click();
    TestBed.tick();
    Array.from(document.querySelectorAll<HTMLButtonElement>('button.mat-mdc-menu-item'))
      .find((botao) => botao.textContent?.trim() === 'Encerrar a demonstração')?.click();
    expect(dialogo.open).toHaveBeenCalledWith(ConfirmacaoDialogo, expect.objectContaining({
      data: {
        titulo: 'Encerrar a demonstração?',
        icone: 'lixeira',
        perigo: true,
        paragrafos: [['Os dados fictícios desta demo são apagados agora. Você pode começar outra quando quiser.']],
        confirmar: 'Encerrar e apagar',
        falha: 'Não foi possível encerrar a demonstração. Tente novamente.',
        acao: expect.any(Function),
      },
    }));
    const [, configuracaoDoDialogo] = dialogo.open.mock.calls[0] as unknown as [unknown, { data: DadosDaConfirmacao }];
    const dados = configuracaoDoDialogo.data;
    dados.acao().subscribe();
    expect(auth.encerrarDemo).toHaveBeenCalledOnce();
    resposta.next(undefined);
    expect(navegarComEstado).not.toHaveBeenCalled();
    expect(auth.sair).not.toHaveBeenCalled();
    usuario.click();
    TestBed.tick();
    Array.from(document.querySelectorAll<HTMLButtonElement>('button.mat-mdc-menu-item'))
      .find((botao) => botao.textContent?.trim() === 'Encerrar a demonstração')?.click();
    confirmada.next(true);
    expect(navegarComEstado).toHaveBeenCalledExactlyOnceWith(['/entrar'], { state: { aviso: 'demo-encerrada' } });
  });

  it('cria a conta pela faixa somente quando confirma o diálogo', () => {
    const cancelada = new Subject<boolean | undefined>();
    const confirmada = new Subject<boolean | undefined>();
    const { fixture, auth, dialogo, navegar, configuracao: configuracaoService } = criar(true);
    configuracaoService.cadastroPublico.set(true);
    auth.demo.set({ criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' });
    auth.encerrarDemo = vi.fn(() => of(undefined));
    dialogo.open.mockReturnValueOnce({ afterClosed: () => cancelada });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => confirmada });
    fixture.detectChanges();
    const elemento = fixture.nativeElement as HTMLElement;
    const botao = elemento.querySelector<HTMLButtonElement>('app-faixa-da-demo button')!;
    botao.click();
    const [, configuracaoDoDialogo] = dialogo.open.mock.calls[0] as unknown as [unknown, { data: DadosDaConfirmacao }];
    const dados = configuracaoDoDialogo.data;
    expect(dialogo.open).toHaveBeenCalledWith(ConfirmacaoDialogo, expect.objectContaining({
      data: {
        titulo: 'Criar a sua conta?',
        icone: 'pessoa',
        perigo: false,
        paragrafos: [['A demonstração termina agora e os dados fictícios são apagados: a conta nova começa vazia.']],
        confirmar: 'Encerrar e criar conta',
        falha: 'Não foi possível encerrar a demonstração. Tente novamente.',
        acao: expect.any(Function),
      },
    }));
    dados.acao().subscribe();
    expect(auth.encerrarDemo).toHaveBeenCalledOnce();
    cancelada.next(undefined);
    expect(navegar).not.toHaveBeenCalled();
    botao.click();
    confirmada.next(true);
    expect(navegar).toHaveBeenCalledExactlyOnceWith('/criar-conta');
  });
});
