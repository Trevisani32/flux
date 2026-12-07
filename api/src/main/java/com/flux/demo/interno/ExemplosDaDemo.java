package com.flux.demo.interno;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Os extratos de exemplo da demonstração (Fatia 08a, decisão 18), gerados do roteiro do dia em que ela foi criada: o mesmo
 * dia dá sempre os mesmos arquivos. As linhas novas têm centavos que o roteiro não usa (não repetem data e valor de nenhum
 * lançamento) e valores longe das recorrências da conta e do cartão: só as linhas escolhidas viram provável duplicada ou ligam
 * a uma ocorrência. A data {@code max(início, hoje − n)} nunca sai do período do arquivo.
 */
final class ExemplosDaDemo {

    static final String CONTA = "Banco Aurora";
    static final String CARTAO = "Cartão Sol";
    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter DD_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    /** Uma linha do arquivo, com o sinal do Flux (a saída e a compra negativas). */
    record Linha(LocalDate data, String descricao, BigDecimal valor) {
    }

    /** {@code fatura}: o mês que a revisão do cartão pede (nulo na conta). {@code conteudo}: o arquivo, em UTF-8. */
    record Arquivo(String nome, String formato, String destino, YearMonth fatura, LocalDate inicio, LocalDate fim, List<Linha> linhas,
                   String conteudo) {

        boolean cartao() {
            return fatura != null;
        }
    }

    private ExemplosDaDemo() {
    }

    static List<Arquivo> de(RoteiroDaDemo roteiro) {
        return List.of(extrato(roteiro), fatura(roteiro));
    }

    static Optional<Arquivo> chamado(RoteiroDaDemo roteiro, String nome) {
        return de(roteiro).stream().filter(arquivo -> arquivo.nome().equals(nome)).findFirst();
    }

    /**
     * Banco Aurora, do dia 1 a hoje: o Freelance do dia 1 e o Mercado de hoje (prováveis duplicadas dos lançados à mão), 5
     * linhas que as regras categorizam, a água atrasada (R$ 76,90: abaixo dos 50% da luz, a única recorrência perto) e 1 sem
     * regra. As novas ficam abaixo de R$ 47,50, a menor diferença que a água aceita.
     */
    static Arquivo extrato(RoteiroDaDemo roteiro) {
        LocalDate hoje = roteiro.hoje();
        LocalDate inicio = hoje.withDayOfMonth(1);
        List<Linha> linhas = new ArrayList<>(List.of(
                new Linha(inicio, "PIX RECEBIDO FREELANCE", lancamento(roteiro, l -> "aurora".equals(l.conta()) && l.data().equals(inicio)
                        && "Freelance Fictício".equals(l.descricao())).valor()),
                new Linha(desde(inicio, hoje, 6), "UBER *TRIP", reais("-23.47")),
                new Linha(desde(inicio, hoje, 5), "IFOOD *PEDIDO", reais("-41.83")),
                new Linha(desde(inicio, hoje, 4), "POSTO ESTRELA FICTICIO", reais("-44.73")),
                new Linha(desde(inicio, hoje, 3), "AGUA E ESGOTO FICTICIO", reais("-76.90")),
                new Linha(desde(inicio, hoje, 2), "FARMACIA FICTICIA", reais("-36.18")),
                new Linha(desde(inicio, hoje, 2), "LAVANDERIA FICTICIA", reais("-32.57")),
                new Linha(desde(inicio, hoje, 1), "MERCADO BOM PRECO", reais("-27.94")),
                new Linha(hoje, "MERCADO BOM PRECO", lancamento(roteiro, l -> "aurora".equals(l.conta()) && l.data().equals(hoje)
                        && "Mercado Bom Preço".equals(l.descricao())).valor())));
        linhas.sort(Comparator.comparing(Linha::data));
        StringBuilder ofx = new StringBuilder("""
                OFXHEADER:100
                DATA:OFXSGML
                VERSION:102
                SECURITY:NONE
                ENCODING:USASCII
                CHARSET:1252
                COMPRESSION:NONE
                OLDFILEUID:NONE
                NEWFILEUID:NONE

                <OFX>
                <SIGNONMSGSRSV1><SONRS><STATUS><CODE>0<SEVERITY>INFO</STATUS><DTSERVER>%s<LANGUAGE>POR</SONRS></SIGNONMSGSRSV1>
                <BANKMSGSRSV1><STMTTRNRS><TRNUID>1<STATUS><CODE>0<SEVERITY>INFO</STATUS>
                <STMTRS><CURDEF>BRL
                <BANKACCTFROM><BANKID>0999<BRANCHID>0001<ACCTID>12345-6<ACCTTYPE>CHECKING</BANKACCTFROM>
                <BANKTRANLIST><DTSTART>%s<DTEND>%s
                """.formatted(quando(hoje), quando(inicio), quando(hoje)));
        for (int i = 0; i < linhas.size(); i++) {
            Linha linha = linhas.get(i);
            ofx.append("<STMTTRN><TRNTYPE>").append(linha.valor().signum() > 0 ? "CREDIT" : "DEBIT").append("<DTPOSTED>")
                    .append(quando(linha.data())).append("<TRNAMT>").append(linha.valor().toPlainString()).append("<FITID>")
                    .append(linha.data().format(AAAAMMDD)).append("EX").append(i + 1).append("<MEMO>").append(linha.descricao())
                    .append("</STMTTRN>\n");
        }
        ofx.append("</BANKTRANLIST>\n</STMTRS></STMTTRNRS></BANKMSGSRSV1>\n</OFX>\n");
        return new Arquivo("extrato-aurora-" + RoteiroDaDemo.nomeDoMes(YearMonth.from(hoje)) + ".ofx", "OFX", CONTA, null, inicio, hoje,
                List.copyOf(linhas), ofx.toString());
    }

    /**
     * A fatura aberta do Cartão Sol (a que fecha depois de hoje), das compras de depois do fechamento anterior até hoje, no
     * CSV do perfil salvo (ponto e vírgula, cabeçalho, dd/MM/aaaa, vírgula decimal, compras positivas): a parcela do Notebook
     * e o Atacado mais recente (prováveis duplicadas dos lançados à mão), uma compra nova em 4 parcelas, o pagamento da fatura
     * anterior (fica de fora), o Spotify de hoje (liga à ocorrência), um estorno e 8 compras novas, 5 delas com regra.
     */
    static Arquivo fatura(RoteiroDaDemo roteiro) {
        LocalDate hoje = roteiro.hoje();
        YearMonth mes = roteiro.datas.sol().mes();
        LocalDate inicio = roteiro.datas.sol().fechamento().minusMonths(1).plusDays(1);
        RoteiroDaDemo.Fatura aberta = roteiro.faturas.get("sol:" + mes);
        RoteiroDaDemo.Fatura anterior = roteiro.faturas.get("sol:" + mes.minusMonths(1));
        RoteiroDaDemo.Lancamento parcela = lancamento(roteiro, l -> aberta.ref().equals(l.fatura())
                && "Notebook Fictício".equals(l.descricao()));
        RoteiroDaDemo.Compra notebook = compra(roteiro, parcela.compra());
        RoteiroDaDemo.Lancamento atacado = roteiro.lancamentos.stream()
                .filter(l -> aberta.ref().equals(l.fatura()) && "Supermercado Atacado Fictício".equals(l.descricao()))
                .max(Comparator.comparing(l -> compra(roteiro, l.compra()).data())).orElseThrow();
        BigDecimal spotify = roteiro.recorrencias.stream().filter(r -> "spotify".equals(r.ref())).findFirst().orElseThrow().valor();
        List<Linha> linhas = new ArrayList<>(List.of(
                new Linha(notebook.data(), "NOTEBOOK FICTICIO PARCELA " + parcela.numeroParcela() + "/" + notebook.parcelas(),
                        parcela.valor()),
                new Linha(desde(inicio, hoje, 20), "LOJA DE MOVEIS FICTICIA PARCELA 1/4", reais("-187.45")),
                new Linha(desde(inicio, hoje, 18), "POSTO ESTRELA FICTICIO", reais("-152.36")),
                new Linha(anterior.vencimento(), "PAGAMENTO RECEBIDO", roteiro.totalDaFatura(anterior.ref())),
                new Linha(desde(inicio, hoje, 15), "PET SHOP FICTICIO", reais("-129.47")),
                new Linha(desde(inicio, hoje, 12), "LIVRARIA FICTICIA", reais("-74.35")),
                new Linha(desde(inicio, hoje, 10), "MERCADO BOM PRECO", reais("-96.21")),
                new Linha(compra(roteiro, atacado.compra()).data(), "ATACADO FICTICIO", atacado.valor()),
                new Linha(desde(inicio, hoje, 8), "CINEMA FICTICIO", reais("-61.83")),
                new Linha(desde(inicio, hoje, 6), "ESTORNO LIVRARIA FICTICIA", reais("74.35")),
                new Linha(desde(inicio, hoje, 5), "FARMACIA FICTICIA", reais("-38.64")),
                new Linha(desde(inicio, hoje, 3), "IFOOD *PEDIDO", reais("-54.87")),
                new Linha(desde(inicio, hoje, 1), "UBER *TRIP", reais("-26.43")),
                new Linha(hoje, "SPOTIFY FICTICIO", spotify.negate())));
        linhas.sort(Comparator.comparing(Linha::data));
        DecimalFormat numero = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(RoteiroDaDemo.PT_BR));
        StringBuilder csv = new StringBuilder("Data;Descrição;Valor\n");
        for (Linha linha : linhas) {
            csv.append(linha.data().format(DD_MM_AAAA)).append(';').append(linha.descricao()).append(';')
                    .append(numero.format(linha.valor().negate())).append('\n');
        }
        return new Arquivo("fatura-sol-" + RoteiroDaDemo.nomeDoMes(mes) + ".csv", "CSV", CARTAO, mes, inicio, hoje, List.copyOf(linhas),
                csv.toString());
    }

    /** {@code n} dias antes de hoje, sem sair do período do arquivo. */
    private static LocalDate desde(LocalDate inicio, LocalDate hoje, int n) {
        LocalDate data = hoje.minusDays(n);
        return data.isBefore(inicio) ? inicio : data;
    }

    private static String quando(LocalDate data) {
        return data.format(AAAAMMDD) + "120000[-3:BRT]";
    }

    private static RoteiroDaDemo.Lancamento lancamento(RoteiroDaDemo roteiro, Predicate<RoteiroDaDemo.Lancamento> filtro) {
        return roteiro.lancamentos.stream().filter(filtro).findFirst().orElseThrow();
    }

    private static RoteiroDaDemo.Compra compra(RoteiroDaDemo roteiro, String ref) {
        return roteiro.compras.stream().filter(compra -> compra.ref().equals(ref)).findFirst().orElseThrow();
    }

    private static BigDecimal reais(String valor) {
        return RoteiroDaDemo.reais(valor);
    }
}
