import { MatDialog } from '@angular/material/dialog';
import { Observable } from 'rxjs';

import { AuthService } from '../auth/auth.service';
import { abrirConfirmacao, ResultadoDaConfirmacao } from '../../shared/confirmacao/confirmacao-dialogo';
import { TEXTOS_DA_DEMO } from './textos-da-demo';

export function abrirEncerrar(dialogo: MatDialog, auth: AuthService): Observable<ResultadoDaConfirmacao> {
  return abrirConfirmacao(dialogo, {
    titulo: TEXTOS_DA_DEMO.dialogos.encerrarTitulo,
    icone: 'lixeira',
    perigo: true,
    paragrafos: [[TEXTOS_DA_DEMO.dialogos.encerrarTexto]],
    confirmar: TEXTOS_DA_DEMO.dialogos.encerrarBotao,
    falha: TEXTOS_DA_DEMO.dialogos.falhaAoEncerrar,
    acao: () => auth.encerrarDemo(),
  });
}

export function abrirCriarConta(dialogo: MatDialog, auth: AuthService): Observable<ResultadoDaConfirmacao> {
  return abrirConfirmacao(dialogo, {
    titulo: TEXTOS_DA_DEMO.dialogos.criarTitulo,
    icone: 'pessoa',
    perigo: false,
    paragrafos: [[TEXTOS_DA_DEMO.dialogos.criarTexto]],
    confirmar: TEXTOS_DA_DEMO.dialogos.criarBotao,
    falha: TEXTOS_DA_DEMO.dialogos.falhaAoEncerrar,
    acao: () => auth.encerrarDemo(),
  });
}
