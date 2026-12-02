import { Component, input, signal } from '@angular/core';

import { Icone } from '../../../shared/icone/icone';
import { MoedaPipe } from '../../../shared/moeda/moeda.pipe';
import { LinhaDoOrcamento } from '../orcamento.service';
import {
  barraDoLimite,
  estadoDoLimite,
  nomeDaLinha,
  previstoDoLimite,
  semLimiteProprio,
  textoDoPercentual,
} from '../apresentacao';

@Component({
  selector: 'app-linha-do-limite',
  imports: [Icone, MoedaPipe],
  templateUrl: './linha-do-limite.html',
})
export class LinhaDoLimite {
  readonly linha = input.required<LinhaDoOrcamento>();
  readonly sub = input(false);
  readonly passado = input(false);
  readonly aberta = signal(false);
  readonly barraDoLimite = barraDoLimite;
  readonly estadoDoLimite = estadoDoLimite;
  readonly nomeDaLinha = nomeDaLinha;
  readonly previstoDoLimite = previstoDoLimite;
  readonly semLimiteProprio = semLimiteProprio;
  readonly textoDoPercentual = textoDoPercentual;

  alternar(): void {
    this.aberta.update((aberta) => !aberta);
  }
}
