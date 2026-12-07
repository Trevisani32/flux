import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { authInterceptor } from '../../../core/auth/auth.interceptor';
import { ConfiguracaoService } from '../../../core/configuracao/configuracao.service';
import { EstadoDaNavegacao } from '../../../core/navegacao/estado-da-navegacao';
import { Entrar } from './entrar';

describe('Entrar', () => {
  const email = 'dev@flux.local';
  const senha = 'senha-de-dev-123';
  const sessao = {
    tokenAcesso: 'token-de-acesso',
    expiraEm: '2026-11-06T12:15:00Z',
    usuario: { id: 1, nome: 'Dev', email, demo: null },
  };

  let httpTesting: HttpTestingController;

  afterEach(() => httpTesting.verify());

  function criarComponente(retorno?: string, opcoes: {
    estado?: Record<string, string>;
    cadastroPublico?: boolean;
    demo?: boolean;
  } = {}): {
    componente: Entrar;
    elemento: HTMLElement;
    navegar: ReturnType<typeof vi.spyOn>;
    atualizar: () => void;
  } {
    TestBed.configureTestingModule({
      imports: [Entrar],
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              queryParamMap: convertToParamMap(retorno === undefined ? {} : { retorno }),
            },
          },
        },
        { provide: EstadoDaNavegacao, useValue: { texto: (chave: string) => opcoes.estado?.[chave] ?? null } },
        {
          provide: ConfiguracaoService,
          useValue: {
            cadastroPublico: signal(opcoes.cadastroPublico ?? false),
            demo: signal(opcoes.demo ?? false),
          },
        },
      ],
    });
    httpTesting = TestBed.inject(HttpTestingController);
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(Entrar);
    fixture.detectChanges();
    return {
      componente: fixture.componentInstance,
      elemento: fixture.nativeElement as HTMLElement,
      navegar,
      atualizar: () => fixture.detectChanges(),
    };
  }

  function preencherFormulario(componente: Entrar): void {
    componente.formulario.setValue({ email, senha });
  }

  it('envia o formulário para entrar', () => {
    const { componente } = criarComponente();
    preencherFormulario(componente);

    componente.entrar();

    const requisicao = httpTesting.expectOne({ method: 'POST', url: '/api/auth/entrar' });
    expect(requisicao.request.body).toEqual({ email, senha });
    requisicao.flush(sessao);
  });

  it('desabilita o botão enquanto a requisição está em andamento', () => {
    const { componente, elemento, atualizar } = criarComponente();
    preencherFormulario(componente);

    componente.entrar();
    atualizar();

    expect(elemento.querySelector<HTMLButtonElement>('button[type="submit"]')?.disabled).toBe(true);
    httpTesting.expectOne('/api/auth/entrar').flush(sessao);
  });

  it('mostra a mensagem de credenciais inválidas e não navega com 401', () => {
    const { componente, elemento, navegar, atualizar } = criarComponente();
    preencherFormulario(componente);

    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(null, { status: 401, statusText: 'Não autorizado' });
    atualizar();

    expect(elemento.querySelector('[role="alert"]')?.textContent?.trim()).toBe('E-mail ou senha inválidos');
    expect(navegar).not.toHaveBeenCalled();
  });

  it('navega para o retorno interno após entrar', () => {
    const { componente, navegar } = criarComponente('/minha-conta/senha');
    preencherFormulario(componente);

    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(sessao);

    expect(navegar).toHaveBeenCalledWith('/minha-conta/senha');
  });

  it('navega para a raiz quando o retorno é uma URL externa', () => {
    const { componente, navegar } = criarComponente('https://exemplo.com');
    preencherFormulario(componente);

    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(sessao);

    expect(navegar).toHaveBeenCalledWith('/');
  });

  it('navega para a raiz quando não há retorno', () => {
    const { componente, navegar } = criarComponente();
    preencherFormulario(componente);

    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(sessao);

    expect(navegar).toHaveBeenCalledWith('/');
  });

  it('liga os rótulos aos campos nativos', () => {
    const { elemento } = criarComponente();
    expect(elemento.querySelector('label[for="entrar-email"]')?.textContent).toBe('E-mail');
    expect(elemento.querySelector('label[for="entrar-senha"]')?.textContent).toBe('Senha');
    expect(elemento.querySelector('#entrar-email')).not.toBeNull();
    expect(elemento.querySelector('#entrar-senha')).not.toBeNull();
  });

  it('mostra erros nativos ao enviar formulário vazio', () => {
    const { componente, elemento, atualizar } = criarComponente();
    componente.entrar();
    atualizar();
    const emailInput = elemento.querySelector('#entrar-email');
    expect(emailInput?.getAttribute('aria-invalid')).toBe('true');
    expect(emailInput?.getAttribute('aria-describedby')).toBe('entrar-email-erro');
    expect(elemento.querySelector('#entrar-email-erro')?.textContent).toBe('Informe o e-mail.');
    expect(elemento.querySelector('#entrar-senha-erro')?.textContent).toBe('Informe a senha.');
    httpTesting.expectNone('/api/auth/entrar');
  });

  it('alterna a visibilidade da senha sem mudar o rótulo', () => {
    const { elemento, atualizar } = criarComponente();
    const botao = elemento.querySelector<HTMLButtonElement>('button[aria-label="Mostrar senha"]');
    const campo = elemento.querySelector<HTMLInputElement>('#entrar-senha');
    expect(botao?.getAttribute('aria-pressed')).toBe('false');
    expect(campo?.type).toBe('password');
    botao?.click();
    atualizar();
    expect(botao?.getAttribute('aria-pressed')).toBe('true');
    expect(campo?.type).toBe('text');
    botao?.click();
    atualizar();
    expect(campo?.type).toBe('password');
  });

  it('com 403 de e-mail não confirmado oferece reenviar e mostra o sucesso', () => {
    const { componente, elemento, atualizar } = criarComponente();
    componente.formulario.setValue({ email: 'Dev@Flux.Local', senha });
    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(
      { detail: 'Confirme seu e-mail para entrar.', codigo: 'EMAIL_NAO_CONFIRMADO' },
      { status: 403, statusText: 'Proibido' },
    );
    atualizar();
    const alerta = elemento.querySelector('[role="alert"]');
    expect(alerta?.querySelector('strong')?.textContent).toBe('Confirme seu e-mail para entrar.');
    expect(alerta?.querySelector('b')?.textContent).toBe('dev@flux.local');
    alerta?.querySelector<HTMLButtonElement>('button')?.click();
    const reenvio = httpTesting.expectOne({ method: 'POST', url: '/api/auth/reenviar-confirmacao' });
    expect(reenvio.request.body).toEqual({ email: 'dev@flux.local' });
    reenvio.flush(null, { status: 202, statusText: 'Aceito' });
    atualizar();
    expect(elemento.querySelector('[role="status"] strong')?.textContent).toBe('Link reenviado.');
  });

  it('mostra muitas tentativas com 429', () => {
    const { componente, elemento, atualizar } = criarComponente();
    preencherFormulario(componente);
    componente.entrar();
    httpTesting.expectOne('/api/auth/entrar').flush(null, { status: 429, statusText: 'Muitas tentativas' });
    atualizar();
    expect(elemento.querySelector('[role="alert"]')?.textContent?.trim()).toBe('Muitas tentativas. Tente de novo em alguns minutos.');
  });

  it('mostra o aviso de conta excluída vindo da navegação', () => {
    const { elemento } = criarComponente(undefined, { estado: { aviso: 'conta-excluida' } });
    expect(elemento.querySelector('[role="status"] strong')?.textContent).toBe('Sua conta foi excluída.');
  });

  it('mostra Criar conta só com o cadastro público ligado e sempre Esqueci a senha', () => {
    const desligado = criarComponente();
    expect(desligado.elemento.querySelector('a[href="/criar-conta"]')).toBeNull();
    expect(desligado.elemento.querySelector('a[href="/esqueci-a-senha"]')?.textContent).toBe('Esqueci a senha');
    TestBed.resetTestingModule();
    const ligado = criarComponente(undefined, { cadastroPublico: true });
    expect(ligado.elemento.querySelector('a[href="/criar-conta"]')?.textContent).toBe('Criar conta');
  });

  it('com a demo ligada, o card vem antes do formulário e Entrar fica contornado', () => {
    const { elemento } = criarComponente(undefined, { demo: true });
    expect(elemento.querySelector('.flux-titulos-publicos p')?.textContent).toBe('Conheça o Flux com dados fictícios ou use a sua conta.');
    expect(elemento.querySelector('#entrar-demo-titulo')?.textContent).toBe('Conheça o Flux sem cadastro');
    expect(elemento.querySelector('.entrar-demo > p')?.textContent)
      .toBe('Um clique cria um usuário só seu, com 12 meses de dados fictícios. Ele é apagado em 24 horas.');
    expect(elemento.querySelector('.entrar-demo__termos')?.textContent)
      .toBe('Ao entrar, você aceita os Termos de uso e a Política de privacidade.');
    const termos = elemento.querySelector<HTMLAnchorElement>('.entrar-demo__termos a[href="/termos-de-uso"]')!;
    const privacidade = elemento.querySelector<HTMLAnchorElement>('.entrar-demo__termos a[href="/privacidade"]')!;
    expect(termos.getAttribute('target')).toBe('_blank');
    expect(termos.getAttribute('rel')).toBe('noopener');
    expect(privacidade.getAttribute('target')).toBe('_blank');
    expect(privacidade.getAttribute('rel')).toBe('noopener');
    const botaoDemo = elemento.querySelector<HTMLButtonElement>('.entrar-demo button')!;
    expect(botaoDemo.textContent?.trim()).toBe('Entrar como demo');
    expect(botaoDemo.classList.contains('mat-mdc-unelevated-button')).toBe(true);
    expect(elemento.querySelectorAll('.mat-mdc-unelevated-button').length).toBe(1);
    expect(elemento.querySelector('.entrar-demo__separador')?.textContent).toBe('ou entre com a sua conta');
    const email = elemento.querySelector('#entrar-email')!;
    const card = elemento.querySelector('.entrar-demo')!;
    const separador = elemento.querySelector('.entrar-demo__separador')!;
    expect(card.compareDocumentPosition(email) & Node.DOCUMENT_POSITION_FOLLOWING).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    expect(separador.compareDocumentPosition(email) & Node.DOCUMENT_POSITION_FOLLOWING).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    const entrar = Array.from(elemento.querySelectorAll('button'))
      .find((botao) => botao.textContent?.trim() === 'Entrar');
    expect(entrar?.classList.contains('mat-mdc-outlined-button')).toBe(true);
    TestBed.resetTestingModule();
    const desligado = criarComponente();
    expect(desligado.elemento.textContent).not.toContain('Entrar como demo');
    expect(desligado.elemento.querySelector('.flux-titulos-publicos p')?.textContent)
      .toBe('Que bom ver você de novo. Use o e-mail e a senha da sua conta.');
  });

  it('entrar como demo desliga o botão, mostra o preparo e vai à raiz', () => {
    const { elemento, navegar, atualizar } = criarComponente('/contas', { demo: true });
    const botao = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((item) => item.textContent?.trim() === 'Entrar como demo');
    botao?.click();
    botao?.click();
    atualizar();
    const pedidos = httpTesting.match({ method: 'POST', url: '/api/auth/demo' });
    expect(pedidos).toHaveLength(1);
    const pedido = pedidos[0];
    expect(pedido.request.body).toEqual({});
    expect(botao?.disabled).toBe(true);
    expect(elemento.querySelector('[role="status"]')?.textContent?.trim())
      .toBe('Preparando a sua demonstração… Criando 12 meses de dados fictícios. Leva um ou dois segundos.');
    pedido.flush({
      tokenAcesso: 'demo',
      expiraEm: '2026-12-02T18:55:00Z',
      usuario: {
        id: 7,
        nome: 'Visitante',
        email: 'demo-0a1b2c3d4e5f6a7b@demo.invalid',
        demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' },
      },
    });
    expect(navegar).toHaveBeenCalledWith('/');
  });

  it('429, 503 e outro erro mostram o alerta do card e religam o botão', () => {
    const erros = [
      [429, 'Muitas demonstrações seguidas.', 'Tente de novo em alguns minutos.'],
      [
        503,
        'A demonstração está cheia agora.',
        'Muita gente está usando ao mesmo tempo. Tente de novo em alguns minutos ou crie uma conta.',
      ],
      [500, 'Não foi possível preparar a demonstração. Tente novamente.', ''],
    ] as const;
    for (const [status, titulo, texto] of erros) {
      TestBed.resetTestingModule();
      const { elemento, atualizar } = criarComponente(undefined, { demo: true });
      const botao = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button'))
        .find((item) => item.textContent?.trim() === 'Entrar como demo');
      botao?.click();
      httpTesting.expectOne('/api/auth/demo').flush(null, { status, statusText: 'Erro' });
      atualizar();
      expect(elemento.querySelector('.entrar-demo [role="alert"] .flux-alerta__titulo')?.textContent).toBe(titulo);
      if (texto === '') {
        expect(elemento.querySelector('.entrar-demo [role="alert"] .flux-alerta__texto')).toBeNull();
      } else {
        expect(elemento.querySelector('.entrar-demo [role="alert"] .flux-alerta__texto')?.textContent).toBe(texto);
      }
      expect(elemento.querySelector('.entrar-demo [role="status"]')).toBeNull();
      expect(botao?.disabled).toBe(false);
    }
  });

  it('os avisos da demonstração vindos da navegação', () => {
    const encerrada = criarComponente(undefined, { estado: { aviso: 'demo-encerrada' }, demo: true });
    expect(encerrada.elemento.querySelector('[role="status"] strong')?.textContent).toBe('Demonstração encerrada.');
    expect(encerrada.elemento.querySelector('[role="status"] .flux-alerta__texto')?.textContent)
      .toBe('Os dados fictícios foram apagados. Você pode começar outra quando quiser.');
    TestBed.resetTestingModule();
    const terminou = criarComponente(undefined, { estado: { aviso: 'demo-terminou' }, demo: true });
    expect(terminou.elemento.querySelector('[role="status"] strong')?.textContent).toBe('A sua demonstração terminou.');
    expect(terminou.elemento.querySelector('[role="status"] .flux-alerta__texto')?.textContent)
      .toBe('Ela durou 24 horas, e os dados fictícios foram apagados.');
    TestBed.resetTestingModule();
    const cheia = criarComponente(undefined, { demo: true, estado: { demo: 'cheia' } });
    expect(cheia.elemento.querySelector('.entrar-demo [role="alert"] .flux-alerta__titulo')?.textContent)
      .toBe('A demonstração está cheia agora.');
    expect(cheia.elemento.querySelector('.entrar-demo [role="alert"] .flux-alerta__texto')?.textContent)
      .toBe('Muita gente está usando ao mesmo tempo. Tente de novo em alguns minutos ou crie uma conta.');
    httpTesting.expectNone('/api/auth/demo');
    const botaoDemo = Array.from(cheia.elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((botao) => botao.textContent?.trim() === 'Entrar como demo');
    expect(botaoDemo?.disabled).toBe(false);
  });
});
