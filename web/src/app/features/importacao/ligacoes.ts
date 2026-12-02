import { formatarMoeda } from '../../shared/moeda/moeda';
import { dataDaOcorrencia, diaComAno, nomeDoPeriodo } from '../recorrencias/frases';
import { CandidataDaLinha, ChaveDaOcorrencia, LinhaDaPrevia, Parecido, PrevistoConfirmado } from './importacao.service';

/** A chave de uma ocorrência na revisão (Fatia 07c): "12:2026-11-01", o valor da opção do seletor "Ligar a". */
export function chaveDaOcorrencia(ocorrencia: ChaveDaOcorrencia): string {
  return `${ocorrencia.recorrenciaId}:${ocorrencia.periodo}`;
}

/** A ligação de cada linha como vem da API (decisão 34): a sugerida, pela chave. */
export function ligacoesSugeridas(linhas: readonly LinhaDaPrevia[]): ReadonlyMap<number, string> {
  return new Map(linhas.flatMap((linha) => (linha.ligacao ? [[linha.linha, chaveDaOcorrencia(linha.ligacao)] as const] : [])));
}

/**
 * Decisão 34: marcar e desmarcar. A escolha da linha desmarcada fica guardada, mas solta (não conta e não vai no pedido).
 * Ao marcar de novo, ela volta se nenhuma linha que já estava marcada a escolheu e se nenhuma marcada antes dela, na
 * `ordem` da revisão, a pegou; senão, a linha fica em "Não ligar".
 */
export function ligacoesAoMarcar(ligacoes: ReadonlyMap<number, string>, antes: ReadonlySet<number>, depois: ReadonlySet<number>,
  ordem: readonly number[]): ReadonlyMap<number, string> {
  const novas = new Map(ligacoes);
  const tomadas = new Set(ordem.filter((linha) => antes.has(linha) && depois.has(linha)).flatMap((linha) => novas.get(linha) ?? []));
  for (const linha of ordem.filter((numero) => !antes.has(numero) && depois.has(numero))) {
    const chave = novas.get(linha);
    if (chave !== undefined && tomadas.has(chave)) {
      novas.delete(linha);
    } else if (chave !== undefined) {
      tomadas.add(chave);
    }
  }
  return novas;
}

/**
 * A opção do seletor "Ligar a": "Internet Fictícia · qui, 26/11 · −R$ 119,90"; a atrasada, "atrasada, 20/11"; a que varia,
 * "≈ −R$ 96,40"; a receita, "+R$ 8.200,00"; noutro ano, a data com o ano.
 */
export function textoDaCandidata(candidata: CandidataDaLinha, hoje: string): string {
  const quando = candidata.atrasada ? `atrasada, ${diaComAno(candidata.data, hoje)}` : dataDaOcorrencia(candidata.data, hoje);
  const valor = candidata.valor > 0 ? `+${formatarMoeda(candidata.valor)}` : formatarMoeda(candidata.valor);
  return `${candidata.descricao} · ${quando} · ${candidata.valorVaria ? '≈ ' : ''}${valor}`;
}

/** Decisão 37: "Parece Aluguel Fictício de novembro, confirmado à mão em 01/11." (a data é a do lançamento confirmado). */
export function fraseDaConfirmacaoAMao(parecido: Parecido, hoje: string): string | null {
  const recorrencia = parecido.recorrencia;
  if (recorrencia == null) {
    return null;
  }
  const periodo = nomeDoPeriodo(recorrencia.frequencia, recorrencia.periodo, hoje);
  return `Parece ${recorrencia.descricao} ${periodo}, confirmado à mão em ${diaComAno(parecido.data, hoje)}.`;
}

/** "1 ligada a previsto" ou "3 ligadas a previstos"; nula sem nenhuma. Contar não é fazer conta com dinheiro. */
export function textoDasLigadas(ligadas: number): string | null {
  if (ligadas === 0) {
    return null;
  }
  return ligadas === 1 ? '1 ligada a previsto' : `${ligadas.toLocaleString('pt-BR')} ligadas a previstos`;
}

/** O que o resultado diz dos previstos confirmados pela importação: o título em negrito, a lista e a nota do desfazer. */
export interface FraseDosPrevistos {
  readonly titulo: string;
  readonly lista: string;
  readonly nota: string;
}

/**
 * Decisão 36: "3 previstos confirmados pela importação:", "Internet Fictícia (26/11), Diarista Fictícia (27/11) e Conta de
 * água Fictícia (20/11)." (a data prevista) e "Desfazer a importação devolve os 3 previstos."; nula sem nenhum.
 */
export function fraseDosPrevistos(previstos: readonly PrevistoConfirmado[], hoje: string): FraseDosPrevistos | null {
  const quantos = previstos.length;
  if (quantos === 0) {
    return null;
  }
  const nomes = previstos.map((previsto) => `${previsto.descricao} (${diaComAno(previsto.data, hoje)})`);
  const lista = quantos === 1 ? nomes[0] : `${nomes.slice(0, -1).join(', ')} e ${nomes[quantos - 1]}`;
  if (quantos === 1) {
    return { titulo: '1 previsto confirmado pela importação:', lista: `${lista}.`, nota: 'Desfazer a importação devolve o previsto.' };
  }
  const total = quantos.toLocaleString('pt-BR');
  return { titulo: `${total} previstos confirmados pela importação:`, lista: `${lista}.`,
    nota: `Desfazer a importação devolve os ${total} previstos.` };
}
