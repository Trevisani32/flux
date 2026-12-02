import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { Observable } from 'rxjs';

import { Alerta } from '../../../shared/alerta/alerta';
import { escreverValorDigitado, lerValorDigitado } from '../../../shared/moeda/valor-digitado';
import { camposDoErro, detalheDoErro, statusDoErro } from '../../auth/erros-http';
import { dicaDoMesAnterior, tituloDosLimites } from '../apresentacao';
import { LimiteParaSalvar, LimitesDoMes, OrcamentoService } from '../orcamento.service';

export interface DadosDosLimites {
  readonly mes: string;
  readonly hoje: string;
}

type ErroDoCampo = 'vazio' | 'invalido' | 'casas' | 'grande' | 'zero';

const MENSAGENS: Readonly<Record<ErroDoCampo, string>> = {
  vazio: 'Informe o limite.',
  invalido: 'Digite um valor como 1.234,56.',
  casas: 'Use no máximo 2 casas decimais.',
  grande: 'Use no máximo 13 dígitos antes da vírgula.',
  zero: 'O limite precisa ser maior que zero.',
};

@Component({
  selector: 'app-limites-dialogo',
  imports: [FormsModule, MatButtonModule, MatDialogModule, Alerta],
  templateUrl: './limites-dialogo.html',
})
export class LimitesDialogo {
  private readonly servico = inject(OrcamentoService);
  private readonly referencia = inject<MatDialogRef<LimitesDialogo, boolean | undefined>>(MatDialogRef);
  readonly dados = inject<DadosDosLimites>(MAT_DIALOG_DATA);
  readonly limites = signal<LimitesDoMes | null>(null);
  readonly valores = signal<Readonly<Record<number, string>>>({});
  readonly erros = signal<Readonly<Record<number, string | null>>>({});
  readonly erroGeral = signal<string | null>(null);
  readonly carregando = signal(true);
  readonly enviando = signal(false);
  readonly dicaDoMesAnterior = dicaDoMesAnterior;
  readonly tituloDosLimites = tituloDosLimites;

  constructor() {
    this.servico.limites(this.dados.mes).subscribe({
      next: (limites) => {
        this.limites.set(limites);
        this.valores.set(Object.fromEntries(
          limites.categorias.map((categoria) => [
            categoria.id,
            categoria.limite === null ? '' : escreverValorDigitado(categoria.limite),
          ]),
        ));
        this.carregando.set(false);
      },
      error: () => this.carregando.set(false),
    });
  }

  valor(id: number): string {
    return this.valores()[id] ?? '';
  }

  erro(id: number): string | null {
    return this.erros()[id] ?? null;
  }

  atualizarValor(id: number, valor: string): void {
    this.valores.update((valores) => ({ ...valores, [id]: valor }));
    this.erros.update((erros) => ({ ...erros, [id]: null }));
  }

  salvar(): void {
    const limites = this.limites();
    if (limites === null) {
      return;
    }
    const erros: Record<number, string | null> = {};
    const paraSalvar: LimiteParaSalvar[] = [];
    for (const categoria of limites.categorias) {
      const valor = this.valor(categoria.id);
      if (valor.trim() === '') {
        continue;
      }
      const lido = lerValorDigitado(valor);
      if ('erro' in lido) {
        erros[categoria.id] = MENSAGENS[lido.erro];
      } else if (lido.valor <= 0) {
        erros[categoria.id] = MENSAGENS.zero;
      } else {
        paraSalvar.push({ categoriaId: categoria.id, limite: lido.valor });
      }
    }
    this.erros.set(erros);
    if (Object.values(erros).some((erro) => erro !== null)) {
      return;
    }
    this.enviando.set(true);
    this.erroGeral.set(null);
    this.servico.salvar(this.dados.mes, paraSalvar).subscribe({
      next: () => this.referencia.close(true),
      error: (erro: unknown) => {
        this.enviando.set(false);
        if (statusDoErro(erro) === 400) {
          this.erroGeral.set(Object.values(camposDoErro(erro))[0] ?? 'Não foi possível salvar os limites. Tente novamente.');
        } else {
          this.erroGeral.set(detalheDoErro(erro, 'Não foi possível salvar os limites. Tente novamente.'));
        }
      },
    });
  }
}

export function abrirLimites(dialogo: MatDialog, dados: DadosDosLimites): Observable<boolean | undefined> {
  return dialogo.open<LimitesDialogo, DadosDosLimites, boolean | undefined>(LimitesDialogo, {
    data: dados,
    panelClass: ['flux-dialogo', 'flux-dialogo--cheio-no-celular'],
    width: '640px',
    maxWidth: 'calc(100vw - 32px)',
    maxHeight: 'calc(100vh - 32px)',
    autoFocus: 'first-heading',
  }).afterClosed();
}
