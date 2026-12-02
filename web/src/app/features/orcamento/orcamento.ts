import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { Subscription } from 'rxjs';

import { AGORA } from '../../core/tempo/agora';
import { detalheDoErro, statusDoErro } from '../auth/erros-http';
import { Alerta } from '../../shared/alerta/alerta';
import { CabecalhoPagina } from '../../shared/cabecalho-pagina/cabecalho-pagina';
import { Card } from '../../shared/card/card';
import { dataIsoNoFuso } from '../../shared/datas/data-curta';
import { EstadoVazio } from '../../shared/estado-vazio/estado-vazio';
import { Icone } from '../../shared/icone/icone';
import { MoedaPipe } from '../../shared/moeda/moeda.pipe';
import { nomeDoMes } from '../lancamentos/apresentacao';
import { mesVizinho } from '../lancamentos/filtros';
import { mesDaUrl, parametrosDoMes } from '../relatorios/apresentacao';
import {
  avisoDaCopia,
  avisoDoMesPassado,
  barraDoLimite,
  mesNaFrase,
  notaDeFora,
  notaDoResumo,
  quantidadeDeLimites,
  saldoDoResumo,
  textoDaCopia,
  vazioDoMes,
} from './apresentacao';
import { abrirLimites } from './limites-dialogo/limites-dialogo';
import { LinhaDoLimite } from './linha-do-limite/linha-do-limite';
import { OrcamentoDoMes, OrcamentoService } from './orcamento.service';

@Component({
  selector: 'app-orcamento',
  imports: [
    MatButtonModule,
    Alerta,
    CabecalhoPagina,
    Card,
    EstadoVazio,
    Icone,
    LinhaDoLimite,
    MoedaPipe,
  ],
  templateUrl: './orcamento.html',
})
export class OrcamentoPagina {
  private readonly rota = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly servico = inject(OrcamentoService);
  private readonly dialogo = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  readonly hoje = dataIsoNoFuso(inject(AGORA)());
  private pedido: Subscription | null = null;

  readonly orcamento = signal<OrcamentoDoMes | null>(null);
  readonly carregando = signal(false);
  readonly falha = signal(false);
  readonly pedidoMes = signal<string | null>(null);
  readonly nomeDoMes = nomeDoMes;
  readonly avisoDoMesPassado = avisoDoMesPassado;
  readonly barraDoLimite = barraDoLimite;
  readonly mesNaFrase = mesNaFrase;
  readonly notaDeFora = notaDeFora;
  readonly notaDoResumo = notaDoResumo;
  readonly quantidadeDeLimites = quantidadeDeLimites;
  readonly saldoDoResumo = saldoDoResumo;
  readonly textoDaCopia = textoDaCopia;
  readonly vazioDoMes = vazioDoMes;
  readonly mesDoSeletor = computed(() => {
    if (this.carregando() || this.falha()) {
      return this.pedidoMes() ?? this.hoje.slice(0, 7);
    }
    return this.orcamento()?.mes ?? this.hoje.slice(0, 7);
  });

  constructor() {
    this.rota.queryParamMap.pipe(takeUntilDestroyed()).subscribe((parametros) => {
      const mes = mesDaUrl(parametros.get('mes'));
      this.pedidoMes.set(mes);
      this.carregar(mes);
    });
  }

  mudarMes(passo: -1 | 1): void {
    this.irPara(mesVizinho(this.mesDoSeletor(), passo));
  }

  irPara(mes: string): void {
    const atual = this.orcamento()?.mesAtual ?? this.hoje.slice(0, 7);
    void this.router.navigate([], {
      relativeTo: this.rota,
      queryParams: parametrosDoMes(mes, atual),
    });
  }

  tentarDeNovo(): void {
    this.carregar(this.pedidoMes());
  }

  editar(): void {
    const orcamento = this.orcamento();
    if (orcamento === null) {
      return;
    }
    abrirLimites(this.dialogo, { mes: orcamento.mes, hoje: this.hoje }).subscribe((salvou) => {
      if (salvou) {
        this.snackBar.open('Limites salvos.', 'Fechar', { duration: 5000 });
        this.carregar(orcamento.mes);
      }
    });
  }

  copiar(): void {
    const orcamento = this.orcamento();
    if (orcamento === null) {
      return;
    }
    this.servico.copiar(orcamento.mes).subscribe({
      next: (copiado) => {
        this.snackBar.open(avisoDaCopia(orcamento.mes, copiado, this.hoje), 'Fechar', { duration: 5000 });
        this.carregar(orcamento.mes);
      },
      error: (erro: unknown) => {
        const mensagem = statusDoErro(erro) === 422
          ? detalheDoErro(erro, 'Não foi possível copiar o orçamento. Tente novamente.')
          : 'Não foi possível copiar o orçamento. Tente novamente.';
        this.snackBar.open(mensagem, 'Fechar', { duration: 5000 });
      },
    });
  }

  private carregar(mes: string | null): void {
    this.pedido?.unsubscribe();
    this.carregando.set(true);
    this.falha.set(false);
    this.pedido = this.servico.doMes(mes).subscribe({
      next: (orcamento) => {
        this.orcamento.set(orcamento);
        this.carregando.set(false);
      },
      error: () => {
        this.falha.set(true);
        this.carregando.set(false);
      },
    });
  }
}
