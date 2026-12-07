import { FUSO_DO_NEGOCIO } from '../../shared/datas/data-por-extenso';

/**
 * Fatia 08a (ADR 0026): os textos da demonstração e as funções que dependem da hora. As horas saem no fuso do negócio,
 * como o resto do Flux; o e2e calcula o texto esperado com a mesma regra.
 */
export const TEXTOS_DA_DEMO = {
  entrar: {
    subtitulo: 'Conheça o Flux com dados fictícios ou use a sua conta.',
    titulo: 'Conheça o Flux sem cadastro',
    texto: 'Um clique cria um usuário só seu, com 12 meses de dados fictícios. Ele é apagado em 24 horas.',
    botao: 'Entrar como demo',
    separador: 'ou entre com a sua conta',
    preparando: 'Preparando a sua demonstração…',
    preparandoTexto: 'Criando 12 meses de dados fictícios. Leva um ou dois segundos.',
    limite: 'Muitas demonstrações seguidas.',
    limiteTexto: 'Tente de novo em alguns minutos.',
    cheia: 'A demonstração está cheia agora.',
    cheiaTexto: 'Muita gente está usando ao mesmo tempo. Tente de novo em alguns minutos ou crie uma conta.',
    falha: 'Não foi possível preparar a demonstração. Tente novamente.',
    encerrada: 'Demonstração encerrada.',
    encerradaTexto: 'Os dados fictícios foram apagados. Você pode começar outra quando quiser.',
    terminou: 'A sua demonstração terminou.',
    terminouTexto: 'Ela durou 24 horas, e os dados fictícios foram apagados.',
  },
  faixa: {
    regiao: 'Aviso da demonstração',
    criarConta: 'Criar minha conta',
  },
  menu: {
    encerrar: 'Encerrar a demonstração',
  },
  dialogos: {
    encerrarTitulo: 'Encerrar a demonstração?',
    encerrarTexto: 'Os dados fictícios desta demo são apagados agora. Você pode começar outra quando quiser.',
    encerrarBotao: 'Encerrar e apagar',
    criarTitulo: 'Criar a sua conta?',
    criarTexto: 'A demonstração termina agora e os dados fictícios são apagados: a conta nova começa vazia.',
    criarBotao: 'Encerrar e criar conta',
    falhaAoEncerrar: 'Não foi possível encerrar a demonstração. Tente novamente.',
  },
  minhaConta: {
    titulo: 'Esta demonstração',
    comecou: 'Começou',
    seraApagada: 'Será apagada',
    dados: 'Dados',
    dadosValor: 'Fictícios, só seus',
    convite: 'Gostou? A sua conta começa vazia, e esta demonstração termina ao criá-la.',
    bloqueado: 'Bloqueado na demonstração',
    semEmail: 'Na demonstração não há e-mail: nenhum aviso é enviado.',
    semSenha: 'Na demonstração não há senha: você entrou pelo botão “Entrar como demo”.',
    exportarSemSenha: 'Na demonstração, o download não pede senha.',
    encerrarTexto: 'Apaga agora esta demonstração e todos os dados fictícios dela. Você pode começar outra quando quiser.',
  },
  exportar: {
    texto: 'Na demonstração, o download não pede senha: os dados são fictícios.',
  },
  importacao: {
    aviso: 'Na demonstração, use os extratos de exemplo.',
    avisoTexto: 'Um extrato seu ficaria guardado aqui até a demo ser apagada.',
    titulo: 'Extratos de exemplo',
    subtitulo: 'Gerados agora, para esta demo.',
    usar: 'Usar este exemplo',
    baixar: 'Baixar',
    falha: 'Não foi possível abrir o exemplo. Tente novamente.',
    resumoOfx: [
      '5 novas, categorizadas pelas regras',
      '2 prováveis duplicadas: o freela e o mercado, já lançados à mão',
      '1 liga à Conta de água atrasada',
      '1 sem regra, para criar uma na hora',
    ],
    resumoCsv: ['Lido pelo perfil de CSV já salvo', '2 parcelas e 1 estorno', 'O Spotify liga à prevista de hoje'],
  },
  dica: {
    titulo: 'Por onde começar',
    fechar: 'Fechar a dica',
    orcamento: 'Orçamento',
    orcamentoLink: 'Ver orçamento',
    orcamentoSemPassar: 'Veja o gasto do mês contra os limites.',
    importacao: 'Importação',
    importacaoMotivo: 'Use o extrato de exemplo: as regras categorizam e uma linha confirma a conta de água.',
    importacaoLink: 'Usar o exemplo',
    confirmar: 'A confirmar',
    confirmarLink: 'Ver a confirmar',
    confirmarSemAtraso: 'Confirme o que vence nos próximos dias.',
    projecao: 'Projeção',
    projecaoLink: 'Ver projeção',
    projecaoSemNegativo: 'Veja o saldo previsto dos próximos meses.',
  },
} as const;

const MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro',
  'dezembro'];

const PARTES = new Intl.DateTimeFormat('pt-BR', {
  weekday: 'long',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
  timeZone: FUSO_DO_NEGOCIO,
});

interface Partes {
  readonly semana: string;
  readonly dia: string;
  readonly mes: string;
  readonly ano: string;
  readonly hora: string;
}

/** O instante no fuso do negócio: "quinta" (sem "-feira"), "03", "12", "2026" e "15:40". */
function partes(instante: Date): Partes {
  const p = Object.fromEntries(PARTES.formatToParts(instante).map((parte) => [parte.type, parte.value]));
  return {
    semana: p['weekday'].replace('-feira', ''), dia: p['day'], mes: p['month'], ano: p['year'], hora: `${p['hour']}:${p['minute']}`,
  };
}

function diaIso(p: Partes): string {
  return `${p.ano}-${p.mes}-${p.dia}`;
}

/**
 * A faixa do desktop. O dia sai do calendário do fuso do negócio: "hoje, às 15:40" quando a demo vence hoje; "amanhã,
 * quinta, 03/12, às 15:40" quando vence amanhã; "quinta, 03/12, às 15:40" em outro dia (só com APP_DEMO_DURACAO maior).
 */
export function textoDaFaixa(expiraEm: string, agora: Date): string {
  const fim = partes(new Date(expiraEm));
  const hoje = partes(agora);
  const amanha = partes(new Date(agora.getTime() + 24 * 60 * 60 * 1000));
  const quando = diaIso(fim) === diaIso(hoje)
    ? `hoje, às ${fim.hora}`
    : `${diaIso(fim) === diaIso(amanha) ? 'amanhã, ' : ''}${fim.semana}, ${fim.dia}/${fim.mes}, às ${fim.hora}`;
  return `Ambiente de demonstração — dados fictícios. Esta demo é só sua e será apagada ${quando}.`;
}

/** A faixa do celular: "Demonstração · dados fictícios · até 03/12, 15:40". */
export function textoDaFaixaCompacta(expiraEm: string): string {
  const fim = partes(new Date(expiraEm));
  return `Demonstração · dados fictícios · até ${fim.dia}/${fim.mes}, ${fim.hora}`;
}

/** O botão do usuário, no lugar do e-mail: "Demonstração até 03/12". */
export function textoDoMenu(expiraEm: string): string {
  const fim = partes(new Date(expiraEm));
  return `Demonstração até ${fim.dia}/${fim.mes}`;
}

/** Minha conta: "quarta, 02/12/2026, às 15:40". */
export function dataDaDemo(instante: string): string {
  const p = partes(new Date(instante));
  return `${p.semana}, ${p.dia}/${p.mes}/${p.ano}, às ${p.hora}`;
}

/** A primeira linha da dica: o roteiro começa no dia 1 do mês, doze meses antes do dia em que a demo foi criada. */
export function introducaoDaDica(criadaEm: string): string {
  const p = partes(new Date(criadaEm));
  const indice = Number(p.mes) - 1;
  const ano = Number(p.ano) - 1;
  return `12 meses de dados fictícios, de ${MESES[indice]} de ${ano} até hoje. Experimente:`;
}

/** O motivo do orçamento: a primeira linha ou subcategoria que passou do limite, na ordem da API. */
export function motivoDoOrcamento(nomeQuePassou: string | null, mes: string): string {
  return nomeQuePassou === null
    ? TEXTOS_DA_DEMO.dica.orcamentoSemPassar
    : `${nomeQuePassou} passou do limite em ${MESES[Number(mes.slice(5, 7)) - 1]}.`;
}

/** O motivo do "A confirmar": a primeira atrasada, com a data prevista dela ("2026-11-29" vira 29/11). */
export function motivoDoConfirmar(descricao: string | null, data: string | null): string {
  return descricao === null || data === null
    ? TEXTOS_DA_DEMO.dica.confirmarSemAtraso
    : `${descricao} está atrasada desde ${data.slice(8, 10)}/${data.slice(5, 7)}.`;
}

/** O motivo da projeção: a primeira conta do aviso, com o primeiro dia negativo. */
export function motivoDaProjecao(conta: string | null, primeiroNegativo: string | null): string {
  return conta === null || primeiroNegativo === null
    ? TEXTOS_DA_DEMO.dica.projecaoSemNegativo
    : `${conta} fica negativo em ${primeiroNegativo.slice(8, 10)}/${primeiroNegativo.slice(5, 7)}.`;
}

/** A linha de cada exemplo: "Banco Aurora · OFX · 01/12 a 02/12 · 9 linhas" ou "Cartão Sol · CSV · fatura de dezembro · 14 linhas". */
export function linhaDoExemplo(exemplo: {
  readonly formato: string;
  readonly destinoNome: string;
  readonly fatura: string | null;
  readonly inicio: string;
  readonly fim: string;
  readonly linhas: number;
}): string {
  const periodo = exemplo.fatura === null
    ? `${exemplo.inicio.slice(8, 10)}/${exemplo.inicio.slice(5, 7)} a ${exemplo.fim.slice(8, 10)}/${exemplo.fim.slice(5, 7)}`
    : `fatura de ${MESES[Number(exemplo.fatura.slice(5, 7)) - 1]}`;
  return `${exemplo.destinoNome} · ${exemplo.formato} · ${periodo} · ${exemplo.linhas} linhas`;
}
