import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../../../core/auth/auth.service';
import { ConfiguracaoService } from '../../../core/configuracao/configuracao.service';
import { statusDoErro } from '../erros-http';
import { LayoutPublico } from '../layout-publico/layout-publico';
import { TEXTOS_DA_DEMO } from '../../../core/demo/textos-da-demo';

@Component({
  selector: 'app-demo',
  imports: [LayoutPublico],
  templateUrl: './demo.html',
})
export class Demo {
  readonly textos = TEXTOS_DA_DEMO.entrar;
  private readonly configuracao = inject(ConfiguracaoService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  constructor() {
    void this.entrar();
  }

  private async entrar(): Promise<void> {
    await this.configuracao.garantir();
    if (!this.configuracao.demo()) {
      await this.router.navigateByUrl('/entrar', { replaceUrl: true });
      return;
    }
    if (this.auth.autenticado()) {
      await this.router.navigateByUrl('/', { replaceUrl: true });
      return;
    }
    this.auth.entrarComoDemo().subscribe({
      next: () => void this.router.navigateByUrl('/', { replaceUrl: true }),
      error: (erro: unknown) => void this.router.navigate(['/entrar'], {
        replaceUrl: true,
        state: { demo: estadoDaDemo(statusDoErro(erro)) },
      }),
    });
  }
}

function estadoDaDemo(status: number | null): 'limite' | 'cheia' | 'falha' {
  return status === 429 ? 'limite' : status === 503 ? 'cheia' : 'falha';
}
