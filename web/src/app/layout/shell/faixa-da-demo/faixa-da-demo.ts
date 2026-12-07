import { DestroyRef, Component, computed, inject, input, output, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';

import { AGORA } from '../../../core/tempo/agora';
import { TEXTOS_DA_DEMO, textoDaFaixa, textoDaFaixaCompacta } from '../../../core/demo/textos-da-demo';

@Component({
  selector: 'app-faixa-da-demo',
  imports: [MatButtonModule],
  host: { '[class.faixa-da-demo--desktop]': 'desktop()' },
  templateUrl: './faixa-da-demo.html',
  styleUrl: './faixa-da-demo.scss',
})
export class FaixaDaDemo {
  readonly expiraEm = input.required<string>();
  readonly desktop = input(false);
  readonly criarConta = input(false);
  readonly criar = output<void>();
  private readonly agora = inject(AGORA);
  private readonly atualizacao = signal(0);

  readonly texto = computed(() => {
    this.atualizacao();
    return this.desktop() ? textoDaFaixa(this.expiraEm(), this.agora()) : textoDaFaixaCompacta(this.expiraEm());
  });
  readonly textos = TEXTOS_DA_DEMO.faixa;

  constructor() {
    const intervalo = setInterval(() => this.atualizacao.update((valor) => valor + 1), 60_000);
    inject(DestroyRef).onDestroy(() => clearInterval(intervalo));
  }
}
