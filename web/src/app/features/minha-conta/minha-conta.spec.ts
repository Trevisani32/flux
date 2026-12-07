import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter, Router } from '@angular/router';
import { Observable, Subject, of, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';

import { AuthService } from '../../core/auth/auth.service';
import { ConfiguracaoService } from '../../core/configuracao/configuracao.service';
import { ConfirmacaoDialogo, DadosDaConfirmacao } from '../../shared/confirmacao/confirmacao-dialogo';
import { ICONES } from '../../shared/icone/icones';
import { ExcluirContaDialogo } from './excluir-conta-dialogo/excluir-conta-dialogo';
import { ExportarDadosDialogo } from './exportar-dados-dialogo/exportar-dados-dialogo';
import { Conta, MinhaContaService } from './minha-conta.service';
import { MinhaConta } from './minha-conta';

const conta: Conta = {
  id: 1,
  nome: 'Ana',
  email: 'ana@teste.local',
  trocaDeEmailPendente: { email: 'novo@teste.local', expiraEm: '2026-11-08T01:40:00Z' },
  termos: { versao: '2026-11-06', aceitosEm: '2026-11-06T12:00:00Z' },
  demo: null,
};

describe('MinhaConta', () => {
  function criar(resposta: () => Observable<Conta> = () => of(conta), opcoes: { cadastroPublico?: boolean } = {}) {
    const servico = { carregar: vi.fn(resposta), renomear: vi.fn(() => of(conta)), pedirTrocaDeEmail: vi.fn(() => of(conta)), excluir: vi.fn() };
    const auth = { atualizarUsuario: vi.fn(), limparSessao: vi.fn(), demo: signal(null), encerrarDemo: vi.fn(() => of(undefined)) };
    const dialogo = { open: vi.fn((): { afterClosed: () => Observable<unknown> } => ({ afterClosed: () => of(false) })) };
    const snackBar = { open: vi.fn() };
    TestBed.configureTestingModule({
      imports: [MinhaConta],
      providers: [
        provideRouter([]),
        { provide: MinhaContaService, useValue: servico },
        { provide: AuthService, useValue: auth },
        {
          provide: ConfiguracaoService,
          useValue: { cadastroPublico: signal(opcoes.cadastroPublico ?? false) },
        },
        { provide: MatDialog, useValue: dialogo },
        { provide: MatSnackBar, useValue: snackBar },
      ],
    });
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const navegarPorUrl = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const fixture = TestBed.createComponent(MinhaConta); fixture.detectChanges();
    return {
      componente: fixture.componentInstance,
      elemento: fixture.nativeElement as HTMLElement,
      atualizar: () => fixture.detectChanges(),
      servico,
      auth,
      dialogo,
      snackBar,
      navegar,
      navegarPorUrl,
    };
  }

  it('mostra conta, pendência, termos e atualiza usuário autenticado', () => {
    const { elemento, auth } = criar();
    expect(elemento.querySelector<HTMLInputElement>('#minha-conta-nome')?.value).toBe('Ana');
    expect(elemento.textContent).toContain('ana@teste.local');
    expect(elemento.textContent).toContain('Confirmado');
    expect(elemento.textContent).toContain('Troca pendente para novo@teste.local');
    expect(elemento.textContent).toContain('07/11/2026 às 22:40');
    expect(elemento.textContent).toContain('Você aceitou a versão de 6 de novembro de 2026.');
    expect(auth.atualizarUsuario).toHaveBeenCalledWith({ id: 1, nome: 'Ana', email: 'ana@teste.local', demo: null });
  });

  it('omite a nota de termos inexistentes', () => {
    const { elemento } = criar(() => of({ ...conta, termos: null }));
    expect(elemento.textContent).not.toContain('Você aceitou a versão');
  });

  it('salva nome e mostra confirmação transitória', () => {
    const { componente, servico, snackBar } = criar();
    componente.formularioNome.setValue({ nome: 'Ana Nova' }); componente.salvarNome();
    expect(servico.renomear).toHaveBeenCalledWith('Ana Nova');
    expect(snackBar.open).toHaveBeenCalledWith('Nome salvo.', 'Fechar', { duration: 5000 });
  });

  it('pede troca de email, atualiza pendência e limpa formulário', () => {
    const atualizada = { ...conta, trocaDeEmailPendente: { email: 'outro@teste.local', expiraEm: '2026-11-08T01:40:00Z' } };
    const { componente, elemento, servico, atualizar } = criar();
    servico.pedirTrocaDeEmail.mockReturnValue(of(atualizada));
    componente.formularioEmail.setValue({ novoEmail: 'outro@teste.local', senhaAtual: 'senha' }); componente.pedirTrocaDeEmail(); atualizar();
    expect(servico.pedirTrocaDeEmail).toHaveBeenCalledWith('outro@teste.local', 'senha');
    expect(elemento.textContent).toContain('Troca pendente para outro@teste.local');
    expect(componente.formularioEmail.getRawValue()).toEqual({ novoEmail: '', senhaAtual: '' });
  });

  it('mostra detalhe de 422 ao pedir troca', () => {
    const { componente, elemento, servico, atualizar } = criar();
    servico.pedirTrocaDeEmail.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 422, error: { detail: 'Senha atual incorreta.' } })));
    componente.formularioEmail.setValue({ novoEmail: 'novo@teste.local', senhaAtual: 'senha' }); componente.pedirTrocaDeEmail(); atualizar();
    expect(elemento.querySelector('[role="alert"]')?.textContent).toContain('Senha atual incorreta.');
  });

  it('mostra limite, mantém email e habilita botão após 429', () => {
    const { componente, elemento, servico, atualizar } = criar();
    servico.pedirTrocaDeEmail.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 429 })));
    componente.formularioEmail.setValue({ novoEmail: 'novo@teste.local', senhaAtual: 'senha' }); componente.pedirTrocaDeEmail(); atualizar();
    const alerta = elemento.querySelector('[role="alert"]');
    expect(alerta?.classList.contains('flux-alerta--erro')).toBe(true);
    expect(alerta?.textContent).toContain('Muitas tentativas. Tente de novo em alguns minutos.');
    const caminhos = Array.from(alerta?.querySelector('app-icone')?.querySelectorAll('path') ?? []).map((caminho) => caminho.getAttribute('d'));
    expect(caminhos).toEqual([...ICONES.relogio]);
    expect(componente.formularioEmail.controls.novoEmail.value).toBe('novo@teste.local');
    const botao = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.trim() === 'Enviar link de confirmação');
    expect(botao).toBeDefined();
    expect(botao?.disabled).toBe(false);
  });

  it('abre diálogo de exclusão com os dados e navega quando confirmado', () => {
    const resposta = new Subject<boolean>();
    const { componente, dialogo, auth, navegar } = criar();
    dialogo.open.mockReturnValue({ afterClosed: () => resposta });
    componente.abrirExclusao();
    expect(dialogo.open).toHaveBeenCalledWith(ExcluirContaDialogo, expect.objectContaining({ data: { email: 'ana@teste.local' }, panelClass: 'flux-dialogo-perigo', autoFocus: '#excluir-conta-senha' }));
    resposta.next(true);
    expect(auth.limparSessao).toHaveBeenCalled();
    expect(navegar).toHaveBeenCalledWith(['/entrar'], { state: { aviso: 'conta-excluida' } });
  });

  it('não faz nada quando o diálogo não confirma exclusão', () => {
    const { componente, auth, dialogo, navegar } = criar();
    dialogo.open.mockReturnValue({ afterClosed: () => of('') });
    componente.abrirExclusao();
    expect(auth.limparSessao).not.toHaveBeenCalled(); expect(navegar).not.toHaveBeenCalled();
  });

  it('o card Exportar meus dados fica antes de Excluir e cada botão abre o diálogo do seu formato', () => {
    const { componente, elemento, dialogo } = criar();
    expect(Array.from(elemento.querySelectorAll('h2')).map((h2) => h2.textContent?.trim())).toContain('Exportar meus dados');
    const titulos = Array.from(elemento.querySelectorAll('h2')).map((h2) => h2.textContent?.trim());
    expect(titulos.indexOf('Exportar meus dados')).toBeLessThan(titulos.indexOf('Excluir minha conta'));
    componente.abrirExportacao('JSON');
    expect(dialogo.open).toHaveBeenLastCalledWith(
      ExportarDadosDialogo,
      expect.objectContaining({ autoFocus: '#exportar-dados-senha', data: { formato: 'JSON', demo: false } }),
    );
    componente.abrirExportacao('CSV');
    expect(dialogo.open).toHaveBeenLastCalledWith(
      ExportarDadosDialogo,
      expect.objectContaining({ autoFocus: '#exportar-dados-senha', data: { formato: 'CSV', demo: false } }),
    );
  });

  it('o arquivo baixado mostra o aviso e o "exportar" da exclusão abre o diálogo do JSON', () => {
    const exportacao = new Subject<string>();
    const exclusao = new Subject<boolean | 'exportar'>();
    const { componente, dialogo, snackBar } = criar();
    dialogo.open.mockReturnValueOnce({ afterClosed: () => exportacao });
    componente.abrirExportacao('JSON');
    exportacao.next('flux-dados-2026-11-24.json');
    expect(snackBar.open).toHaveBeenCalledWith('Arquivo baixado: flux-dados-2026-11-24.json', 'Fechar', { duration: 5000 });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => exclusao });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => of('') });
    componente.abrirExclusao();
    exclusao.next('exportar');
    expect(dialogo.open).toHaveBeenLastCalledWith(
      ExportarDadosDialogo,
      expect.objectContaining({ autoFocus: '#exportar-dados-senha', data: { formato: 'JSON', demo: false } }),
    );
  });

  it('oferece nova tentativa quando carregar falha', () => {
    const { elemento, servico, atualizar } = criar(() => throwError(() => new Error('falha')));
    expect(elemento.textContent).toContain('Não foi possível carregar a sua conta.');
    const botao = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.trim() === 'Tentar de novo');
    expect(botao).toBeDefined();
    botao?.click(); atualizar();
    expect(servico.carregar).toHaveBeenCalledTimes(2);
  });

  it('na demo, o card da demonstração, e-mail e senha bloqueados e Encerrar no lugar de Excluir', () => {
    const demo = { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' };
    const { elemento } = criar(() => of({ ...conta, demo }), { cadastroPublico: true });
    const titulos = Array.from(elemento.querySelectorAll('h2')).map((titulo) => titulo.textContent?.trim());
    expect(titulos[0]).toBe('Esta demonstração');
    expect(Array.from(elemento.querySelectorAll('.minha-conta__dados-demo dt'))
      .map((item) => item.textContent)).toEqual(['Começou', 'Será apagada', 'Dados']);
    expect(Array.from(elemento.querySelectorAll('.minha-conta__dados-demo dd'))
      .map((item) => item.textContent))
      .toEqual(['quarta, 02/12/2026, às 15:40', 'quinta, 03/12/2026, às 15:40', 'Fictícios, só seus']);
    const cardDaDemo = elemento.querySelector('.minha-conta__demo')!;
    expect(cardDaDemo.querySelector('p')?.textContent)
      .toBe('Gostou? A sua conta começa vazia, e esta demonstração termina ao criá-la.');
    expect(Array.from(cardDaDemo.querySelectorAll('button')).map((botao) => botao.textContent?.trim()))
      .toEqual(['Criar minha conta']);
    const email = elemento.querySelector('section[aria-labelledby="minha-conta-email"]')!;
    const senha = elemento.querySelector('section[aria-labelledby="minha-conta-senha"]')!;
    expect(email.querySelector('.flux-pilula')?.textContent).toBe('Bloqueado na demonstração');
    expect(senha.querySelector('.flux-pilula')?.textContent).toBe('Bloqueado na demonstração');
    expect(email.querySelector('.minha-conta__texto')?.textContent).toBe('Na demonstração não há e-mail: nenhum aviso é enviado.');
    expect(senha.querySelector('.minha-conta__texto')?.textContent)
      .toBe('Na demonstração não há senha: você entrou pelo botão “Entrar como demo”.');
    expect(elemento.querySelector('#minha-conta-novo-email')).toBeNull();
    expect(elemento.textContent).not.toContain('Trocar senha');
    const termos = elemento.querySelector('section[aria-labelledby="minha-conta-documentos"]')!;
    expect(termos.querySelector('.minha-conta__nota')?.textContent)
      .toBe('Você aceitou a versão de 6 de novembro de 2026 ao entrar na demonstração.');
    const exportar = elemento.querySelector('section[aria-labelledby="minha-conta-exportar"]')!;
    expect(Array.from(exportar.querySelectorAll('.minha-conta__nota')).map((nota) => nota.textContent)).toEqual([
      'Uma cópia de tudo o que você guardou no Flux, para guardar ou levar a outro serviço.',
      'Na demonstração, o download não pede senha.',
      'Não vão: a senha, as sessões e os códigos internos de segurança.',
    ]);
    expect(elemento.textContent).not.toContain('Excluir minha conta');
    expect(elemento.querySelector('h2#minha-conta-encerrar')?.textContent?.trim()).toBe('Encerrar a demonstração');
    expect(Array.from(elemento.querySelectorAll('section[aria-labelledby="minha-conta-encerrar"] button'))
      .map((botao) => botao.textContent?.trim())).toEqual(['Encerrar a demonstração']);
    TestBed.resetTestingModule();
    const cadastroFechado = criar(() => of({ ...conta, demo }), { cadastroPublico: false });
    expect(cadastroFechado.elemento.textContent)
      .not.toContain('Gostou? A sua conta começa vazia, e esta demonstração termina ao criá-la.');
    const temCriarConta = Array.from(cadastroFechado.elemento.querySelectorAll('button'))
      .some((botao) => botao.textContent?.trim() === 'Criar minha conta');
    expect(temCriarConta).toBe(false);
  });

  it('a lista do exportar tem recorrências e orçamentos, e na demo o diálogo vai sem senha', () => {
    const comum = criar();
    expect(Array.from(comum.elemento.querySelectorAll('.minha-conta__incluidos li'))
      .map((item) => item.textContent?.trim())).toEqual([
        'Contas e saldos iniciais',
        'Categorias',
        'Lançamentos e transferências',
        'Cartões, faturas e compras',
        'Importações e perfis de CSV',
        'Regras de categorização',
        'Recorrências',
        'Orçamentos',
        'Seu perfil e o aceite dos termos',
      ]);
    Array.from(comum.elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((botao) => botao.textContent?.trim() === 'Baixar tudo (JSON)')?.click();
    expect(comum.dialogo.open).toHaveBeenLastCalledWith(
      ExportarDadosDialogo,
      expect.objectContaining({ autoFocus: '#exportar-dados-senha', data: { formato: 'JSON', demo: false } }),
    );
    TestBed.resetTestingModule();
    const demo = criar(() => of({ ...conta, demo: { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' } }));
    Array.from(demo.elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((botao) => botao.textContent?.trim() === 'Baixar tudo (JSON)')?.click();
    expect(demo.dialogo.open).toHaveBeenLastCalledWith(
      ExportarDadosDialogo,
      expect.objectContaining({ autoFocus: 'first-heading', data: { formato: 'JSON', demo: true } }),
    );
  });

  it('cria ou encerra a demonstração somente depois da confirmação', () => {
    const demo = { criadaEm: '2026-12-02T18:40:00Z', expiraEm: '2026-12-03T18:40:00Z' };
    const criarCancelada = new Subject<boolean | undefined>();
    const criarConfirmada = new Subject<boolean | undefined>();
    const encerrarConfirmada = new Subject<boolean | undefined>();
    const { elemento, auth, dialogo, navegar, navegarPorUrl } = criar(() => of({ ...conta, demo }), { cadastroPublico: true });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => criarCancelada });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => criarConfirmada });
    dialogo.open.mockReturnValueOnce({ afterClosed: () => encerrarConfirmada });
    const criarConta = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((botao) => botao.textContent?.trim() === 'Criar minha conta')!;
    criarConta.click();
    const [, configuracaoCriar] = dialogo.open.mock.calls[0] as unknown as [unknown, { data: DadosDaConfirmacao }];
    const dadosCriar = configuracaoCriar.data;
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
    dadosCriar.acao().subscribe();
    expect(auth.encerrarDemo).toHaveBeenCalledOnce();
    criarCancelada.next(undefined);
    expect(navegarPorUrl).not.toHaveBeenCalled();
    criarConta.click();
    criarConfirmada.next(true);
    expect(navegarPorUrl).toHaveBeenCalledExactlyOnceWith('/criar-conta');
    const encerrar = Array.from(elemento.querySelectorAll<HTMLButtonElement>('button'))
      .find((botao) => botao.textContent?.trim() === 'Encerrar a demonstração')!;
    encerrar.click();
    const [, configuracaoEncerrar] = dialogo.open.mock.calls[2] as unknown as [unknown, { data: DadosDaConfirmacao }];
    const dadosEncerrar = configuracaoEncerrar.data;
    expect(dialogo.open).toHaveBeenLastCalledWith(ConfirmacaoDialogo, expect.objectContaining({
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
    dadosEncerrar.acao().subscribe();
    expect(auth.encerrarDemo).toHaveBeenCalledTimes(2);
    encerrarConfirmada.next(true);
    expect(navegar).toHaveBeenCalledExactlyOnceWith(['/entrar'], { state: { aviso: 'demo-encerrada' } });
  });
});
