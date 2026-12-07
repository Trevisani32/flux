import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import {
  introducaoDaDica,
  motivoDoConfirmar,
  motivoDoOrcamento,
  motivoDaProjecao,
  TEXTOS_DA_DEMO,
} from '../../core/demo/textos-da-demo';
import { AGORA } from '../../core/tempo/agora';
import { Alerta } from '../../shared/alerta/alerta';
import { CabecalhoPagina } from '../../shared/cabecalho-pagina/cabecalho-pagina';
import { Card } from '../../shared/card/card';
import { dataIsoNoFuso } from '../../shared/datas/data-curta';
import { dataPorExtenso } from '../../shared/datas/data-por-extenso';
import { EstadoVazio } from '../../shared/estado-vazio/estado-vazio';
import { Icone } from '../../shared/icone/icone';
import { SaldoEmDestaque } from '../../shared/saldo-em-destaque/saldo-em-destaque';
import { Valor } from '../../shared/valor/valor';
import { textoDoTotal } from '../cartoes/apresentacao';
import { CartoesService, ListaDeCartoes } from '../cartoes/cartoes.service';
import { abrirCompra } from '../cartoes/compra-dialogo/compra-dialogo';
import { abrirPagamento } from '../cartoes/pagamento-dialogo/pagamento-dialogo';
import { CategoriasService, ListaDeCategorias } from '../categorias/categorias.service';
import { corDaConta, quantidadeDeContasAtivas, tipoDaConta } from '../contas/apresentacao';
import { ContasService, ListaDeContas } from '../contas/contas.service';
import { nomeDoMesSemAno } from '../lancamentos/apresentacao';
import { mesDe } from '../lancamentos/filtros';
import { abrirDialogoDeLancamento, contaPadrao } from '../lancamentos/lancamento-dialogo/lancamento-dialogo';
import { ItemDaLista, LancamentosService, ListaDoMes } from '../lancamentos/lancamentos.service';
import { LinhaDoLancamento } from '../lancamentos/linha-do-lancamento/linha-do-lancamento';
import { textoDoAviso, tituloDoAviso } from '../projecao/frases';
import { AvisoDaProjecao, ProjecaoService } from '../projecao/projecao.service';
import { maisAte, notaDoAConfirmar } from '../recorrencias/frases';
import { FluxoDaOcorrencia } from '../recorrencias/fluxo-da-ocorrencia';
import { LinhaDaOcorrencia } from '../recorrencias/linha-da-ocorrencia/linha-da-ocorrencia';
import { AConfirmar, RecorrenciasService } from '../recorrencias/recorrencias.service';
import { barraDoLimite, linhaDoInicio } from '../orcamento/apresentacao';
import { LinhaDoOrcamento, OrcamentoDoMes, OrcamentoService } from '../orcamento/orcamento.service';
import { metaDaProximaFatura, proximasFaturas, tituloDaProximaFatura } from './proximas-faturas';

/**
 * Saldo total, contas, o mês e os últimos lançamentos (decisão 32 da 03b); "Importar extrato" no topo (04a). Fatia 05a
 * (decisão 26): o card "Cartões", com a fatura aberta de cada cartão ativo, no lugar do "Em breve".
 */
@Component({
  selector: 'app-inicio',
  imports: [
    MatButtonModule,
    RouterLink,
    Alerta,
    CabecalhoPagina,
    Card,
    EstadoVazio,
    Icone,
    LinhaDaOcorrencia,
    LinhaDoLancamento,
    SaldoEmDestaque,
    Valor,
  ],
  templateUrl: './inicio.html',
  styleUrl: './inicio.scss',
})
export class Inicio {
  private readonly auth = inject(AuthService);
  private readonly contasService = inject(ContasService);
  private readonly cartoesService = inject(CartoesService);
  private readonly lancamentosService = inject(LancamentosService);
  private readonly recorrenciasService = inject(RecorrenciasService);
  private readonly projecaoService = inject(ProjecaoService);
  private readonly orcamentoService = inject(OrcamentoService);
  private readonly fluxoDaOcorrencia = inject(FluxoDaOcorrencia);
  private readonly dialogo = inject(MatDialog);
  private readonly agora = inject(AGORA)();

  readonly tipoDaConta = tipoDaConta;
  readonly corDaConta = corDaConta;
  readonly quantidadeDeContasAtivas = quantidadeDeContasAtivas;
  readonly nomeDoMesSemAno = nomeDoMesSemAno;
  readonly textoDoTotal = textoDoTotal;
  readonly tituloDaProximaFatura = tituloDaProximaFatura;
  readonly metaDaProximaFatura = metaDaProximaFatura;
  readonly titulo = computed(() => `Olá, ${this.auth.usuario()?.nome ?? ''}`);
  readonly textosDaDemo = TEXTOS_DA_DEMO;
  readonly introducaoDaDica = introducaoDaDica;
  readonly hoje = dataPorExtenso(this.agora);
  readonly hojeIso = dataIsoNoFuso(this.agora);
  readonly contas = signal<ListaDeContas | null>(null);
  /** Sem os cartões (erro ao carregar), o card "Cartões" só some. */
  readonly cartoes = signal<ListaDeCartoes | null>(null);
  readonly mes = signal<ListaDoMes | null>(null);
  readonly ultimos = signal<readonly ItemDaLista[] | null>(null);
  /** Sem a resposta, o card some, como o de próximas faturas. */
  readonly aConfirmar = signal<AConfirmar | null>(null);
  /** Sem resposta ou erro, o aviso não aparece e o Início continua disponível. */
  readonly avisoDaProjecao = signal<AvisoDaProjecao | null>(null);
  readonly orcamento = signal<OrcamentoDoMes | null>(null);
  private readonly dicaFechada = signal(false);
  readonly dicaDaDemo = computed(() => {
    const usuario = this.auth.usuario();
    if (usuario === null || usuario.demo === null || this.dicaFechada()
      || localStorage.getItem(chaveDaDica(usuario.id)) === '1') {
      return null;
    }
    return usuario.demo;
  });
  readonly motivoDoOrcamento = computed(() => {
    const orcamento = this.orcamento();
    return motivoDoOrcamento(nomeQuePassou(orcamento?.categorias ?? []), orcamento?.mes ?? this.hojeIso.slice(0, 7));
  });
  readonly motivoDoConfirmar = computed(() => {
    const atrasada = this.aConfirmar()?.ocorrencias.find((ocorrencia) => ocorrencia.atrasada);
    return motivoDoConfirmar(atrasada?.descricao ?? null, atrasada?.data ?? null);
  });
  readonly motivoDaProjecao = computed(() => {
    const conta = this.avisoDaProjecao()?.contas[0];
    return motivoDaProjecao(conta?.contaNome ?? null, conta?.primeiroNegativo ?? null);
  });
  readonly falhaAoCarregar = signal(false);
  private readonly categorias = signal<ListaDeCategorias | null>(null);
  readonly temInvestimento = computed(() => this.contas()?.ativas.some((conta) => conta.tipo === 'INVESTIMENTO') ?? false);
  readonly temContaAtiva = computed(() => (this.contas()?.ativas.length ?? 0) > 0);
  /** O cartão do mês só aparece com algum lançamento no mês. */
  readonly mesComLancamentos = computed(() => {
    const mes = this.mes();
    return mes !== null && mes.quantidadeLancamentos + mes.quantidadeTransferencias > 0 ? mes : null;
  });
  readonly faturas = computed(() => proximasFaturas(this.cartoes()?.ativos ?? []));
  readonly notaDoAConfirmar = notaDoAConfirmar;
  readonly maisAte = maisAte;
  readonly tituloDoAviso = tituloDoAviso;
  readonly textoDoAviso = textoDoAviso;
  readonly barraDoLimite = barraDoLimite;
  readonly linhaDoInicio = linhaDoInicio;
  constructor() {
    this.carregar();
    // O "Desfazer" de um importado excluído volta depois que o diálogo fechou (Fatia 04a).
    this.lancamentosService.restaurado$.pipe(takeUntilDestroyed()).subscribe(() => this.carregar());
    this.fluxoDaOcorrencia.mudou$.pipe(takeUntilDestroyed()).subscribe(() => {
      this.carregarAConfirmar();
      this.carregarAvisoDaProjecao();
      this.carregarOrcamento();
    });
    inject(CategoriasService).listar().subscribe({
      next: (categorias) => this.categorias.set(categorias),
      error: () => this.categorias.set(null),
    });
  }

  /**
   * Novo (item null) ou Editar, com o mesmo diálogo da tela de Lançamentos; a parcela e o estorno abrem a compra (05a), e o
   * pagamento de fatura, o diálogo dele (05b).
   */
  abrir(item: ItemDaLista | null): void {
    const contas = this.contas();
    const categorias = this.categorias();
    if (contas === null || categorias === null) {
      return;
    }
    if (item !== null && item.tipo === 'PAGAMENTO_FATURA') {
      abrirPagamento(this.dialogo, { cartaoId: null, mes: null, pagamentoId: item.id, hoje: this.hojeIso }).subscribe((resultado) => {
        if (resultado !== undefined) {
          this.carregar();
        }
      });
      return;
    }
    if (item !== null && item.compraId !== undefined && item.compraId !== null) {
      abrirCompra(this.dialogo, { tipo: item.estorno === true ? 'ESTORNO' : 'COMPRA', id: item.compraId, cartaoId: null, hoje: this.hojeIso, categorias })
        .subscribe((resultado) => {
          if (resultado !== undefined) {
            this.carregar();
          }
        });
      return;
    }
    abrirDialogoDeLancamento(this.dialogo, {
      item,
      hoje: this.hojeIso,
      contas,
      categorias,
      contaPadrao: contaPadrao(contas.ativas, null, this.lancamentosService.ultimaConta),
    }).subscribe((resultado) => {
      if (resultado !== undefined) {
        this.carregar();
      }
    });
  }

  fecharDica(): void {
    const usuario = this.auth.usuario();
    if (usuario?.demo === null || usuario === null) {
      return;
    }
    localStorage.setItem(chaveDaDica(usuario.id), '1');
    this.dicaFechada.set(true);
  }

  private carregar(): void {
    this.contasService.listar().subscribe({
      next: (lista) => this.contas.set(lista),
      error: () => this.falhaAoCarregar.set(true),
    });
    this.cartoesService.listar().subscribe({
      next: (cartoes) => this.cartoes.set(cartoes),
      error: () => this.cartoes.set(null),
    });
    // Sem os lançamentos, o Início continua com as contas: os dois cartões só somem.
    this.lancamentosService.listar({
      mes: mesDe(this.hojeIso),
      conta: null,
      cartao: null,
      categoria: null,
      tipo: null,
      busca: '',
      previstos: false,
    }).subscribe({
      next: (mes) => this.mes.set(mes),
      error: () => this.mes.set(null),
    });
    this.lancamentosService.ultimos().subscribe({
      next: (ultimos) => this.ultimos.set(ultimos),
      error: () => this.ultimos.set(null),
    });
    this.carregarAConfirmar();
    this.carregarAvisoDaProjecao();
    this.carregarOrcamento();
  }

  private carregarAConfirmar(): void {
    this.recorrenciasService.aConfirmar().subscribe({
      next: (aConfirmar) => this.aConfirmar.set(aConfirmar),
      error: () => this.aConfirmar.set(null),
    });
  }

  private carregarAvisoDaProjecao(): void {
    this.projecaoService.aviso().subscribe({
      next: (aviso) => this.avisoDaProjecao.set(aviso),
      error: () => this.avisoDaProjecao.set(null),
    });
  }

  private carregarOrcamento(): void {
    this.orcamentoService.doMes(null).subscribe({
      next: (orcamento) => this.orcamento.set(orcamento),
      error: () => this.orcamento.set(null),
    });
  }
}

function chaveDaDica(usuarioId: number): string {
  return `flux-dica-demo-${usuarioId}`;
}

function nomeQuePassou(categorias: readonly LinhaDoOrcamento[]): string | null {
  for (const categoria of categorias) {
    if ((categoria.passou ?? 0) > 0) {
      return categoria.nome;
    }
  }
  for (const categoria of categorias) {
    const subcategoria = categoria.subcategorias.find((item) => (item.passou ?? 0) > 0);
    if (subcategoria !== undefined) {
      return subcategoria.nome;
    }
  }
  return null;
}
