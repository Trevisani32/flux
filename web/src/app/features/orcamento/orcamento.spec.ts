import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, convertToParamMap, ParamMap, provideRouter, Router } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { AGORA } from '../../core/tempo/agora';
import { DEZEMBRO_VAZIO, NOVEMBRO, OUTUBRO } from './dados-de-teste';
import { OrcamentoPagina } from './orcamento';
import { OrcamentoService } from './orcamento.service';

describe('OrcamentoPagina', () => {
  afterEach(() => TestBed.resetTestingModule());

  function criar(orcamento = NOVEMBRO, parametros: Record<string, string> = {}) {
    const url = new BehaviorSubject<ParamMap>(convertToParamMap(parametros));
    const servico = {
      doMes: vi.fn(() => of(orcamento)),
      copiar: vi.fn(() => of({ de: '2026-11', limites: 9, arquivadas: 1 })),
    };
    const dialogo = { open: vi.fn(() => ({ afterClosed: () => of(true) })) };
    const snackBar = { open: vi.fn() };
    TestBed.configureTestingModule({
      imports: [OrcamentoPagina],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { queryParamMap: url.asObservable() } },
        { provide: OrcamentoService, useValue: servico },
        { provide: MatDialog, useValue: dialogo },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: AGORA, useValue: () => new Date('2026-11-25T12:00:00-03:00') },
      ],
    });
    const fixture = TestBed.createComponent(OrcamentoPagina);
    fixture.detectChanges();
    return {
      fixture,
      elemento: fixture.nativeElement as HTMLElement,
      dialogo,
      router: TestBed.inject(Router),
      servico,
      snackBar,
      url,
    };
  }

  function textos(elementos: Iterable<Element>): string[] {
    return Array.from(elementos).map((elemento) => elemento.textContent?.trim() ?? '');
  }

  function botao(elemento: HTMLElement, nome: string): HTMLButtonElement {
    return Array.from(elemento.querySelectorAll<HTMLButtonElement>('button')).find((item) => {
      return item.textContent?.replace(/\s+/g, ' ').trim() === nome || item.getAttribute('aria-label') === nome;
    })!;
  }

  it('novembro com limites: o resumo, as linhas na ordem da API e o que fica fora', () => {
    const { elemento } = criar();
    expect(elemento.querySelector('h1')?.textContent).toBe('Orçamento');
    expect(elemento.querySelector('.orcamento__nome-do-mes')?.textContent?.replace(/\s+/g, ' ').trim())
      .toBe('novembro de 2026');
    expect(textos(elemento.querySelectorAll('.orcamento__resumo > div .orcamento__rotulo')))
      .toEqual(['Orçado', 'Gasto', 'Sobram']);
    expect(textos(elemento.querySelectorAll('.orcamento__resumo > div .orcamento__numero')))
      .toEqual(['R$\u00a07.250,00', 'R$\u00a06.918,35', 'R$\u00a0331,65']);
    expect(textos(elemento.querySelectorAll('.orcamento__resumo > div .orcamento__nota')))
      .toEqual(['9 limites', 'nas categorias orçadas', '95,4% usado']);
    expect(elemento.querySelector('.orcamento__resumo')?.classList.contains('orcamento__resumo--perto')).toBe(true);
    expect(elemento.querySelector('.orcamento__nota-da-barra.flux-so-desktop')?.textContent)
      .toBe('Perto do limite · com o previsto (R$\u00a0686,10), passa R$\u00a0354,45.');
    expect(elemento.querySelector('.orcamento__nota-da-barra.flux-so-celular')?.textContent)
      .toBe('95,4% · com o previsto, passa R$\u00a0354,45.');
    const linhas = Array.from(elemento.querySelectorAll('ul.orcamento__linhas > li > app-linha-do-limite > .orcamento__linha'));
    expect(textos(linhas.map((linha) => linha.querySelector('.orcamento__nome-texto')!)))
      .toEqual(['Compras', 'Alimentação', 'Assinaturas', 'Moradia', 'Saúde', 'Transporte', 'Educação', 'Lazer']);
    expect(linhas[0].classList.contains('orcamento__linha--passou')).toBe(true);
    expect(textos(linhas[0].querySelectorAll('.orcamento__percentual, .orcamento__texto-do-estado')))
      .toEqual(['115,0%', 'Passou R$\u00a089,90']);
    const valoresDaMoradia = linhas[3].querySelectorAll(
      '.orcamento__valores, .orcamento__percentual, .orcamento__texto-do-estado, .orcamento__previsto',
    );
    expect(textos(valoresDaMoradia)).toEqual([
      'R$\u00a02.480,00 de R$\u00a02.600,00',
      '95,4%',
      'Perto do limite · sobram R$\u00a0120,00',
      '+ R$\u00a0586,20 previsto · Com o previsto, passa R$\u00a0466,20.',
    ]);
    expect(textos(elemento.querySelectorAll('.orcamento__fora-nome'))).toEqual(['Sem categoria', 'Impostos e taxas Arquivada']);
    expect(textos(elemento.querySelectorAll('.orcamento__fora-valor'))).toEqual(['R$\u00a0252,00', 'R$\u00a098,00']);
    expect(elemento.querySelector('.orcamento__total-de-fora')?.textContent).toBe('R$\u00a0350,00');
    expect(elemento.querySelector('.orcamento__nota-de-fora')?.textContent?.replace(/\s+/g, ' ').trim())
      .toBe('Gasto orçado + fora do orçamento = R$ 7.268,35, as despesas de novembro em Relatórios.');
    expect(textos(elemento.querySelectorAll<HTMLButtonElement>('.orcamento__editar, .orcamento__editar-celular')))
      .toEqual(['Editar limites', 'Editar limites']);
    expect(textos(elemento.querySelectorAll('.orcamento__legenda li')))
      .toEqual(['Gasto', 'Previsto', '80% ou mais', '100% ou mais']);
  });

  it('as subcategorias abrem como em Relatórios', () => {
    const { fixture, elemento } = criar();
    const alimentacao = botao(elemento, 'Subcategorias de Alimentação');
    const lista = elemento.querySelector<HTMLUListElement>(`#${alimentacao.getAttribute('aria-controls')}`)!;
    expect(alimentacao.getAttribute('aria-expanded')).toBe('false');
    expect(lista.hidden).toBe(true);
    alimentacao.click();
    fixture.detectChanges();
    expect(alimentacao.getAttribute('aria-expanded')).toBe('true');
    expect(lista.hidden).toBe(false);
    expect(textos(lista.querySelectorAll('.orcamento__nome-texto')))
      .toEqual(['Delivery', 'Mercado', 'Restaurante', 'Direto em Alimentação']);
    expect(lista.querySelector('.orcamento__texto-do-estado')?.textContent).toBe('Passou R$\u00a050,00');
    expect(lista.querySelectorAll('.orcamento__sem-limite')[0]?.textContent).toBe('sem limite próprio');
    expect(lista.querySelectorAll('.orcamento__nome--direto')).toHaveLength(1);
    const moradia = botao(elemento, 'Subcategorias de Moradia');
    const subcategorias = elemento.querySelector<HTMLUListElement>(`#${moradia.getAttribute('aria-controls')}`)!;
    moradia.click();
    fixture.detectChanges();
    expect(textos(subcategorias.querySelectorAll('.orcamento__nome-texto')))
      .toEqual(['Aluguel', 'Direto em Moradia', 'Condomínio', 'Contas da casa']);
    expect(textos(subcategorias.querySelectorAll('.orcamento__sem-limite')))
      .toEqual([
        'sem limite próprio',
        'sem limite próprio · + R$\u00a0180,00 previsto',
        'sem limite próprio',
        'sem limite próprio · + R$\u00a0406,20 previsto',
      ]);
  });

  it('dezembro sem limite oferece a cópia; copiar avisa e recarrega', () => {
    const { fixture, elemento, servico, snackBar } = criar(DEZEMBRO_VAZIO);
    expect(elemento.querySelector('.estado-vazio__titulo')?.textContent).toBe('Sem orçamento em dezembro');
    expect(elemento.querySelector('.estado-vazio__texto')?.textContent).toBe('Copie os limites de novembro ou defina novos.');
    const textosDaCopia = elemento.querySelectorAll(
      '.orcamento__copiar .flux-so-desktop, .orcamento__copiar .flux-so-celular, .orcamento__nota-da-copia',
    );
    expect(textos(textosDaCopia))
      .toEqual(['Copiar de novembro (9 limites, R$\u00a07.250,00)', 'Copiar de novembro', '9 limites, R$\u00a07.250,00']);
    expect(botao(elemento, 'Definir limites')).toBeDefined();
    expect(elemento.querySelector('.orcamento__editar')).toBeNull();
    elemento.querySelector<HTMLButtonElement>('.orcamento__copiar')!.click();
    fixture.detectChanges();
    expect(servico.copiar).toHaveBeenCalledWith('2026-12');
    expect(snackBar.open).toHaveBeenCalledWith(
      'Orçamento de dezembro copiado de novembro: 9 limites. 1 categoria arquivada ficou fora.',
      'Fechar',
      { duration: 5000 },
    );
    expect(servico.doMes).toHaveBeenLastCalledWith('2026-12');
    servico.copiar.mockReturnValueOnce(throwError(() => new HttpErrorResponse({
      status: 422,
      error: { detail: 'Este mês já tem orçamento. Edite os limites.' },
    })));
    elemento.querySelector<HTMLButtonElement>('.orcamento__copiar')!.click();
    expect(snackBar.open).toHaveBeenLastCalledWith('Este mês já tem orçamento. Edite os limites.', 'Fechar', { duration: 5000 });
  });

  it('outubro já passou: só leitura', () => {
    const { elemento } = criar(OUTUBRO, { mes: '2026-10' });
    expect(elemento.querySelector('.flux-alerta__titulo')?.textContent).toBe('Outubro já passou: os limites ficam como foram.');
    expect(textos(elemento.querySelectorAll<HTMLButtonElement>('.orcamento__editar, .orcamento__editar-celular'))).toEqual([]);
    const linhas = Array.from(elemento.querySelectorAll('ul.orcamento__linhas > li > app-linha-do-limite > .orcamento__linha'));
    expect(textos(linhas.map((linha) => linha.querySelector('.orcamento__nome-texto')!))).toEqual(['Lazer', 'Moradia', 'Viagens']);
    expect(textos(linhas[2].querySelectorAll('.orcamento__nome-texto, .flux-pilula, .orcamento__texto-do-estado')))
      .toEqual(['Viagens', 'Arquivada', 'Sobraram R$\u00a0500,00']);
    expect(linhas[0].querySelector('.orcamento__texto-do-estado')?.textContent)
      .toBe('Perto do limite · sobraram R$\u00a012,22');
    expect(elemento.querySelectorAll('.orcamento__rotulo')[2]?.textContent).toBe('Sobraram');
  });

  it('o mês vem da URL e as setas param no primeiro e no último mês', () => {
    const { fixture, elemento, router, servico, url } = criar(OUTUBRO, { mes: '2026-10' });
    const navegar = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    expect(servico.doMes).toHaveBeenCalledWith('2026-10');
    expect(botao(elemento, 'Mês anterior').disabled).toBe(true);
    botao(elemento, 'Próximo mês').click();
    expect(navegar).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { mes: null } }));
    servico.doMes.mockReturnValue(of({ ...NOVEMBRO, mes: '2027-11', ultimoMes: '2027-11' }));
    url.next(convertToParamMap({ mes: '2027-11' }));
    fixture.detectChanges();
    expect(botao(elemento, 'Próximo mês').disabled).toBe(true);
  });

  it('Editar limites abre o diálogo e, salvo, avisa e recarrega; a falha tem Tentar de novo', () => {
    const { fixture, elemento, dialogo, servico, snackBar, url } = criar();
    botao(elemento, 'Editar limites').click();
    fixture.detectChanges();
    expect(dialogo.open).toHaveBeenCalledTimes(1);
    expect(snackBar.open).toHaveBeenCalledWith('Limites salvos.', 'Fechar', { duration: 5000 });
    expect(servico.doMes).toHaveBeenLastCalledWith('2026-11');
    servico.doMes.mockReturnValueOnce(throwError(() => new Error('falhou'))).mockReturnValueOnce(of(NOVEMBRO));
    url.next(convertToParamMap({ mes: '2026-10' }));
    fixture.detectChanges();
    expect(elemento.querySelector('.flux-alerta__titulo')?.textContent).toBe('Não foi possível carregar o orçamento.');
    botao(elemento, 'Tentar de novo').click();
    expect(servico.doMes).toHaveBeenLastCalledWith('2026-10');
  });
});
