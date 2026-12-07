import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { authInterceptor, JA_REPETIDA } from './auth.interceptor';
import { AuthService } from './auth.service';
import { SessaoResponse } from './sessao';

describe('authInterceptor', () => {
  const sessaoInicial: SessaoResponse = {
    tokenAcesso: 'token-inicial',
    expiraEm: '2026-11-06T12:15:00Z',
    usuario: { id: 1, nome: 'Dev', email: 'dev@flux.local', demo: null },
  };
  const sessaoRenovada: SessaoResponse = {
    ...sessaoInicial,
    tokenAcesso: 'token-renovado',
  };

  let auth: AuthService;
  let httpTesting: HttpTestingController;
  let router: Router;
  let navegar: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    auth = TestBed.inject(AuthService);
    httpTesting = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });

  afterEach(() => httpTesting.verify());

  function prepararSessao(): void {
    auth.entrar('dev@flux.local', 'senha-de-dev-123').subscribe();
    httpTesting.expectOne('/api/auth/entrar').flush(sessaoInicial);
  }

  it('põe o Bearer em rotas protegidas e não o põe nas rotas de autenticação', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/usuarios/me').subscribe();
    const protegida = httpTesting.expectOne('/api/usuarios/me');
    expect(protegida.request.headers.get('Authorization')).toBe('Bearer token-inicial');
    protegida.flush({});

    TestBed.inject(HttpClient).post('/api/auth/entrar', {}).subscribe();
    const autenticacao = httpTesting.expectOne('/api/auth/entrar');
    expect(autenticacao.request.headers.has('Authorization')).toBe(false);
    autenticacao.flush(sessaoInicial);
  });

  it('não põe Bearer na configuração pública', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/publico/configuracao').subscribe();
    const publica = httpTesting.expectOne('/api/publico/configuracao');
    expect(publica.request.headers.has('Authorization')).toBe(false);
    publica.flush({});
  });

  it('renova a sessão e repete a requisição com o token novo após 401', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/usuarios/me').subscribe();
    httpTesting.expectOne('/api/usuarios/me').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(sessaoRenovada);

    const repetida = httpTesting.expectOne('/api/usuarios/me');
    expect(repetida.request.headers.get('Authorization')).toBe('Bearer token-renovado');
    repetida.flush({});
  });

  it('compartilha a renovação quando duas requisições recebem 401 ao mesmo tempo', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/contas').subscribe();
    TestBed.inject(HttpClient).get('/api/categorias').subscribe();
    httpTesting.expectOne('/api/contas').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/categorias').flush(null, { status: 401, statusText: 'Não autorizado' });

    const renovacoes = httpTesting.match('/api/auth/renovar');
    expect(renovacoes).toHaveLength(1);
    renovacoes[0].flush(sessaoRenovada);

    httpTesting.expectOne('/api/contas').flush({});
    httpTesting.expectOne('/api/categorias').flush({});
  });

  it('limpa a sessão e navega para entrar quando a renovação falha', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/usuarios/me').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/usuarios/me').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(null, { status: 401, statusText: 'Não autorizado' });

    expect(auth.autenticado()).toBe(false);
    expect(navegar).toHaveBeenCalledWith(['/entrar'], { queryParams: { retorno: router.url } });
  });

  it('mantém o retorno do usuário comum quando duas requisições falham na mesma renovação', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/contas').subscribe({ error: () => undefined });
    TestBed.inject(HttpClient).get('/api/categorias').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/contas').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/categorias').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(null, { status: 401, statusText: 'Não autorizado' });

    expect(navegar.mock.calls).toEqual([
      [['/entrar'], { queryParams: { retorno: router.url } }],
      [['/entrar'], { queryParams: { retorno: router.url } }],
    ]);
  });

  it('não renova novamente uma requisição repetida que recebe 401', () => {
    prepararSessao();

    TestBed.inject(HttpClient).get('/api/usuarios/me', {
      context: new HttpContext().set(JA_REPETIDA, true),
    }).subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/usuarios/me').flush(null, { status: 401, statusText: 'Não autorizado' });

    httpTesting.expectNone('/api/auth/renovar');
  });

  it('quando a renovação da demo falha, vai ao Entrar com o aviso de que terminou', () => {
    const visitante: SessaoResponse = {
      tokenAcesso: 'token-demo',
      expiraEm: '2026-12-02T18:55:00Z',
      usuario: {
        id: 7,
        nome: 'Visitante',
        email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
        demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
      },
    };
    auth.entrarComoDemo().subscribe();
    httpTesting.expectOne('/api/auth/demo').flush(visitante);
    TestBed.inject(HttpClient).get('/api/contas').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/contas').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(null, { status: 401, statusText: 'Não autorizado' });
    expect(auth.usuario()).toBeNull();
    expect(navegar.mock.calls).toEqual([[['/entrar'], { state: { aviso: 'demo-terminou' } }]]);
  });

  it('o pedido da demo que falha depois da sessão limpa também leva o aviso, sem o retorno', () => {
    const visitante: SessaoResponse = {
      tokenAcesso: 'token-demo',
      expiraEm: '2026-12-02T18:55:00Z',
      usuario: {
        id: 7,
        nome: 'Visitante',
        email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
        demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
      },
    };
    auth.entrarComoDemo().subscribe();
    httpTesting.expectOne('/api/auth/demo').flush(visitante);
    TestBed.inject(HttpClient).get('/api/contas').subscribe({ error: () => undefined });
    TestBed.inject(HttpClient).get('/api/categorias').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/contas').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(null, { status: 401, statusText: 'Não autorizado' });
    expect(auth.usuario()).toBeNull();

    httpTesting.expectOne('/api/categorias').flush(null, { status: 401, statusText: 'Não autorizado' });
    httpTesting.expectOne('/api/auth/renovar').flush(null, { status: 401, statusText: 'Não autorizado' });

    expect(navegar.mock.calls).toEqual([
      [['/entrar'], { state: { aviso: 'demo-terminou' } }],
      [['/entrar'], { state: { aviso: 'demo-terminou' } }],
    ]);
  });
});
