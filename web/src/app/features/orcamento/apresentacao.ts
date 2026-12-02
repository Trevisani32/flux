import { naEscala } from '../../shared/graficos/escalas';
import { formatarMoeda } from '../../shared/moeda/moeda';
import { nomeDoMes } from '../lancamentos/apresentacao';
import { CopiaDoOrcamento, Copiado, NivelDoOrcamento, ResumoDoOrcamento } from './orcamento.service';

const UMA_CASA = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
const INTEIRO = new Intl.NumberFormat('pt-BR');

/** O que o estado de uma linha (ou do resumo) precisa: os números vêm prontos da API. */
export interface EstadoDoLimite {
  readonly nivel: NivelDoOrcamento | null;
  readonly sobra: number | null;
  readonly passou: number | null;
}

/** "95,4%" (o percentual vem da API com 1 casa, HALF_UP). */
export function textoDoPercentual(percentual: number): string {
  return `${UMA_CASA.format(percentual)}%`;
}

/** O mês numa frase: "novembro" no ano de hoje; noutro ano, "janeiro de 2027". */
export function mesNaFrase(mes: string, hoje: string): string {
  const nome = nomeDoMes(mes);
  return mes.slice(0, 4) === hoje.slice(0, 4) ? nome.split(' ')[0] : nome;
}

/** "1 limite" ou "9 limites". */
export function quantidadeDeLimites(quantidade: number): string {
  return quantidade === 1 ? '1 limite' : `${INTEIRO.format(quantidade)} limites`;
}

/**
 * Decisão 43: "Passou R$ 142,35" (passou do limite); "No limite" ou "No limite · sobram R$ 0,50" (100,0% sem passar);
 * "Perto do limite · sobram R$ 120,00" (de 80,0% a 99,9%); "Sobram R$ 186,00". No mês que já passou, "sobraram". Sem
 * limite, nulo.
 */
export function estadoDoLimite(estado: EstadoDoLimite, passado: boolean): string | null {
  if (estado.nivel === null || estado.sobra === null || estado.passou === null) {
    return null;
  }
  const sobram = passado ? 'sobraram' : 'sobram';
  if (estado.passou > 0) {
    return `Passou ${formatarMoeda(estado.passou)}`;
  }
  if (estado.nivel === 'DENTRO') {
    return `${passado ? 'Sobraram' : 'Sobram'} ${formatarMoeda(estado.sobra)}`;
  }
  if (estado.nivel === 'PASSOU') {
    return estado.sobra === 0 ? 'No limite' : `No limite · ${sobram} ${formatarMoeda(estado.sobra)}`;
  }
  return `Perto do limite · ${sobram} ${formatarMoeda(estado.sobra)}`;
}

/** Decisão 39: "Delivery" ou, na subcategoria com limite cuja principal não tem, "Alimentação › Delivery". */
export function nomeDaLinha(linha: { readonly nome: string; readonly nomeDaPrincipal: string | null }): string {
  return linha.nomeDaPrincipal === null ? linha.nome : `${linha.nomeDaPrincipal} › ${linha.nome}`;
}

/** A linha sem limite (subcategoria ou "Direto em"): "sem limite próprio" ou "sem limite próprio · + R$ 406,20 previsto". */
export function semLimiteProprio(previsto: number): string {
  return previsto > 0 ? `sem limite próprio · + ${formatarMoeda(previsto)} previsto` : 'sem limite próprio';
}

/** Decisão 43: "+ R$ 586,20 previsto · Com o previsto, passa R$ 466,20."; sem previsto, nulo. */
export function previstoDoLimite(previsto: number, passaComPrevisto: number | null): string | null {
  if (previsto <= 0) {
    return null;
  }
  const passa = passaComPrevisto === null ? '' : ` · Com o previsto, passa ${formatarMoeda(passaComPrevisto)}.`;
  return `+ ${formatarMoeda(previsto)} previsto${passa}`;
}

/** Decisão 44, a terceira coluna do resumo: "Sobram R$ 331,65" (ou "Sobraram", ou "Passou") com "95,4% usado". */
export function saldoDoResumo(resumo: ResumoDoOrcamento, passado: boolean): { rotulo: string; valor: number; nota: string } {
  const nota = `${textoDoPercentual(resumo.percentual)} usado`;
  if (resumo.passou > 0) {
    return { rotulo: 'Passou', valor: resumo.passou, nota };
  }
  return { rotulo: passado ? 'Sobraram' : 'Sobram', valor: resumo.sobra, nota };
}

/**
 * A nota da barra do resumo. Desktop: "Perto do limite · com o previsto (R$ 686,10), passa R$ 354,45." (ou "No limite" no
 * 100,0% sem passar, "Passou do limite", ou "+ R$ 686,10 previsto" quando o previsto não passa); nula sem nada a dizer.
 * Celular: "95,4% · com o previsto, passa R$ 354,45.", "95,4% · + R$ 686,10 previsto" ou só "95,4%".
 */
export function notaDoResumo(resumo: ResumoDoOrcamento, curta: boolean): string | null {
  const previsto = resumo.passaComPrevisto !== null
    ? `com o previsto${curta ? '' : ` (${formatarMoeda(resumo.previsto)})`}, passa ${formatarMoeda(resumo.passaComPrevisto)}.`
    : resumo.previsto > 0 ? `+ ${formatarMoeda(resumo.previsto)} previsto` : null;
  if (curta) {
    return [textoDoPercentual(resumo.percentual), previsto].filter((parte) => parte !== null).join(' · ');
  }
  const nivel = resumo.nivel === 'DENTRO' ? null
    : resumo.passou > 0 ? 'Passou do limite' : resumo.nivel === 'PASSOU' ? 'No limite' : 'Perto do limite';
  const nota = [nivel, previsto].filter((parte) => parte !== null).join(' · ');
  return nota === '' ? null : nota.charAt(0).toLocaleUpperCase('pt-BR') + nota.slice(1);
}

/**
 * Decisão 46, a linha do Início, depois de "Orçamento: ": no desktop, "R$ 6.918,35" em destaque e " de R$ 7.250,00 · 4 perto
 * do limite e 2 acima"; no celular, "95,4%" e " de R$ 7.250,00 · 2 acima".
 */
export function linhaDoInicio(resumo: ResumoDoOrcamento, curta: boolean): { destaque: string; resto: string } {
  const perto = !curta && resumo.perto > 0 ? `${INTEIRO.format(resumo.perto)} perto do limite` : null;
  const acima = resumo.acima > 0 ? `${INTEIRO.format(resumo.acima)} acima` : null;
  const contagem = [perto, acima].filter((parte) => parte !== null).join(' e ');
  return {
    destaque: curta ? textoDoPercentual(resumo.percentual) : formatarMoeda(resumo.gasto),
    resto: ` de ${formatarMoeda(resumo.orcado)}${contagem === '' ? '' : ` · ${contagem}`}`,
  };
}

/** Decisão 41: "Copiar de novembro (9 limites, R$ 7.250,00)"; no celular, "Copiar de novembro" e a nota "9 limites, R$ 7.250,00". */
export function textoDaCopia(copia: CopiaDoOrcamento, hoje: string): { completo: string; curto: string; nota: string } {
  const curto = `Copiar de ${mesNaFrase(copia.mes, hoje)}`;
  const nota = `${quantidadeDeLimites(copia.limites)}, ${formatarMoeda(copia.orcado)}`;
  return { completo: `${curto} (${nota})`, curto, nota };
}

/** Decisão 41: "Orçamento de dezembro copiado de novembro: 9 limites. 1 categoria arquivada ficou fora." */
export function avisoDaCopia(mes: string, copiado: Copiado, hoje: string): string {
  const fora = copiado.arquivadas === 0 ? ''
    : copiado.arquivadas === 1 ? ' 1 categoria arquivada ficou fora.'
      : ` ${INTEIRO.format(copiado.arquivadas)} categorias arquivadas ficaram fora.`;
  const limites = quantidadeDeLimites(copiado.limites);
  return `Orçamento de ${mesNaFrase(mes, hoje)} copiado de ${mesNaFrase(copiado.de, hoje)}: ${limites}.${fora}`;
}

/** Decisão 40: "Outubro já passou: os limites ficam como foram." */
export function avisoDoMesPassado(mes: string, hoje: string): string {
  const nome = mesNaFrase(mes, hoje);
  return `${nome.charAt(0).toLocaleUpperCase('pt-BR')}${nome.slice(1)} já passou: os limites ficam como foram.`;
}

/**
 * Decisão 41, o mês sem limite: "Sem orçamento em dezembro", com "Copie os limites de novembro ou defina novos." quando dá
 * para copiar, "Defina os limites de gasto do mês." quando não dá, e sem texto no mês que já passou.
 */
export function vazioDoMes(mes: string, editavel: boolean, copia: CopiaDoOrcamento | null,
  hoje: string): { titulo: string; texto: string | null } {
  const titulo = `Sem orçamento em ${mesNaFrase(mes, hoje)}`;
  if (!editavel) {
    return { titulo, texto: null };
  }
  const texto = copia === null ? 'Defina os limites de gasto do mês.'
    : `Copie os limites de ${mesNaFrase(copia.mes, hoje)} ou defina novos.`;
  return { titulo, texto };
}

/** Decisão 44: "Gasto orçado + fora do orçamento = R$ 7.268,35, as despesas de novembro em Relatórios." */
export function notaDeFora(despesasDoMes: number, mes: string, hoje: string): string {
  return `Gasto orçado + fora do orçamento = ${formatarMoeda(despesasDoMes)}, as despesas de ${mesNaFrase(mes, hoje)} em Relatórios.`;
}

/** Decisão 45: o título do diálogo, "Limites de novembro", e a dica de cada campo, "outubro R$ 2.455,30". */
export function tituloDosLimites(mes: string, hoje: string): string {
  return `Limites de ${mesNaFrase(mes, hoje)}`;
}

export function dicaDoMesAnterior(mesAnterior: string, gasto: number, hoje: string): string {
  return `${mesNaFrase(mesAnterior, hoje)} ${formatarMoeda(gasto)}`;
}

/**
 * A barra do limite, em % da largura (ADR 0020: desenhar não é fazer conta com dinheiro): o gasto, preso a 100%, e o
 * previsto listrado logo depois, até o fim da barra.
 */
export function barraDoLimite(gasto: number, previsto: number, limite: number): { gasto: number; previsto: number } {
  const doGasto = naEscala(gasto, limite);
  return { gasto: doGasto, previsto: Math.min(naEscala(previsto, limite), 100 - doGasto) };
}
