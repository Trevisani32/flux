package com.flux.demo.interno;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.flux.compartilhado.texto.TextoComparavel;

/**
 * O roteiro da demonstração para uma data (Fatia 08a, decisões 19 e 20): o que gravar, sem banco e sem sorteio. Cada linha
 * tem uma referência ({@code ref}) que a gravação troca pelo id; as categorias vão pelo caminho ("Alimentação/Mercado").
 */
final class RoteiroDaDemo {

    static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter MES_E_ANO = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM", PT_BR);
    private static final DateTimeFormatter AAAAMMDD = DateTimeFormatter.BASIC_ISO_DATE;

    record Conta(String ref, String nome, String tipo, String cor, BigDecimal saldoInicial, LocalDate arquivadaEm) {
    }

    record Categoria(String ref, String nome, LocalDate criadaEm, LocalDate arquivadaEm) {
    }

    record Cartao(String ref, String nome, BigDecimal limite, int diaFechamento, int diaVencimento, String cor) {
    }

    record Fatura(String ref, String cartao, YearMonth mes, LocalDate fechamento, LocalDate vencimento, LocalDate pagaForaEm) {
    }

    record Importacao(String ref, String conta, String cartao, String fatura, String formato, String nomeArquivo, LocalDate inicio,
                      LocalDate fim, int importadas, int duplicadas, LocalDate criadaEm, boolean desfeita) {
    }

    record Compra(String ref, String cartao, String tipo, LocalDate data, BigDecimal valorTotal, int parcelas, String importacao) {
    }

    /** {@code chave}: a chave de importação com "{}" no lugar do id da conta ou do cartão. */
    record Lancamento(String ref, String conta, LocalDate data, String descricao, BigDecimal valor, String tipo, String categoria,
                      String importacao, String descricaoBanco, String chave, String transferencia, String faturaPaga,
                      String cartao, String fatura, String compra, Integer numeroParcela) {
    }

    record Transferencia(String ref, LocalDate data) {
    }

    record PerfilCsv(String conta, String cartao) {
    }

    record Regra(int posicao, String texto, String natureza, String categoria, String cartao, String descricao) {
    }

    record Recorrencia(String ref, String descricao, BigDecimal valor, String tipo, String categoria, String conta, String cartao,
                       String frequencia, Integer dia, LocalDate comecaEm, LocalDate terminaEm, boolean valorVaria) {
    }

    record Ocorrencia(String recorrencia, LocalDate periodo, LocalDate dataPrevista, String situacao, String lancamento,
                      String compra) {
    }

    record Orcamento(YearMonth mes, String categoria, BigDecimal limite) {
    }

    final DatasDaDemo datas;
    final List<Conta> contas = new ArrayList<>();
    final List<Categoria> categorias = new ArrayList<>();
    final List<Cartao> cartoes = new ArrayList<>();
    final Map<String, Fatura> faturas = new LinkedHashMap<>();
    final List<Importacao> importacoes = new ArrayList<>();
    final List<Compra> compras = new ArrayList<>();
    final List<Lancamento> lancamentos = new ArrayList<>();
    final List<Transferencia> transferencias = new ArrayList<>();
    final List<PerfilCsv> perfis = new ArrayList<>();
    final List<Regra> regras = new ArrayList<>();
    final List<Recorrencia> recorrencias = new ArrayList<>();
    final List<Ocorrencia> ocorrencias = new ArrayList<>();
    final List<Orcamento> orcamentos = new ArrayList<>();
    private final List<YearMonth> meses = new ArrayList<>();
    private int sequencia;

    private RoteiroDaDemo(LocalDate hoje) {
        this.datas = DatasDaDemo.de(hoje);
        for (YearMonth mes = YearMonth.from(datas.inicio()); !mes.isAfter(YearMonth.from(hoje)); mes = mes.plusMonths(1)) {
            meses.add(mes);
        }
    }

    static RoteiroDaDemo para(LocalDate hoje) {
        RoteiroDaDemo roteiro = new RoteiroDaDemo(hoje);
        roteiro.montar();
        return roteiro;
    }

    LocalDate hoje() {
        return datas.hoje();
    }

    /** O mês {@code k} do roteiro: 0 é o primeiro (12 meses antes do atual), 12 é o atual. */
    YearMonth mes(int k) {
        return meses.get(k);
    }

    private void montar() {
        LocalDate hoje = hoje();
        contas.add(new Conta("aurora", "Banco Aurora", "CORRENTE", "OURO", reais("3700.00"), null));
        contas.add(new Conta("poupanca", "Poupança Horizonte", "POUPANCA", "AZUL", reais("6000.00"), null));
        contas.add(new Conta("carteira", "Carteira", "CARTEIRA", null, reais("180.00"), null));
        contas.add(new Conta("investimentos", "Investimentos Lua", "INVESTIMENTO", "ROXO", reais("10000.00"), null));
        LocalDate encerramento = mes(6).atDay(20);
        contas.add(new Conta("antiga", "Conta antiga Fictícia", "CORRENTE", null, reais("900.00"), encerramento));
        categorias.add(new Categoria("viagens", "Viagens", mes(7).atDay(1), mes(9).atDay(1)));
        cartoes.add(new Cartao("sol", "Cartão Sol", reais("6000.00"), datas.sol().diaFechamento(), datas.sol().diaVencimento(),
                "LARANJA"));
        cartoes.add(new Cartao("lua", "Cartão Lua", reais("3500.00"), datas.lua().diaFechamento(), datas.lua().diaVencimento(),
                "ROXO"));
        perfis.add(new PerfilCsv("aurora", null));
        perfis.add(new PerfilCsv(null, "sol"));
        regras();
        importacoes.add(new Importacao("imp-outubro", "aurora", null, null, "CSV", "extrato-aurora-" + nomeDoMes(mes(10)) + ".csv",
                mes(10).atDay(1), mes(10).atEndOfMonth(), 0, 0, mes(11).atDay(1), false));
        importacoes.add(new Importacao("imp-novembro", "aurora", null, null, "OFX", "extrato-aurora-" + nomeDoMes(mes(11)) + ".ofx",
                mes(11).atDay(1), mes(11).atEndOfMonth(), 0, 0, mes(12).atDay(1), false));
        importacoes.add(new Importacao("imp-repetido", "aurora", null, null, "OFX", "extrato-repetido.ofx", mes(9).atDay(1),
                mes(9).atEndOfMonth(), 12, 0, mes(10).atDay(2), true));
        recorrenciasEOcorrencias();
        for (int k = 0; k <= 12; k++) {
            doMes(k);
        }
        transferencia("antiga", "aurora", encerramento, saldoDaContaAntiga(encerramento), "Encerramento da conta antiga");
        lancar("aurora", datas.ultimoDoMes(), "Seguro residencial Fictício", "-89.90", "Moradia/Contas da casa");
        lancar("aurora", mes(7).atDay(12), "Hotel Fictício", "-680.00", "Viagens");
        compraParcelada("sol", mes(5).atDay(11), "Notebook Fictício", "4800.00", 10, "Compras");
        compraParcelada("lua", mes(8).atDay(5), "Geladeira Fictícia", "3600.00", 10, "Compras");
        compraParcelada("sol", mes(11).atDay(17), "Tênis Fictício", "480.00", 3, "Compras");
        estorno("lua", mes(11).atDay(19), "Estorno Loja Fictícia", "60.00");
        importacaoDaFatura();
        pagamentos();
        contarImportacoes();
        seguroDoCarro();
        orcamentos();
        if (hoje.isBefore(datas.inicio())) {
            throw new IllegalStateException("Data inválida: " + hoje);
        }
    }

    private void regras() {
        regras.add(new Regra(1, "MERCADO BOM PRECO", "DESPESA", "Alimentação/Mercado", null, "Mercado Bom Preço"));
        regras.add(new Regra(2, "UBER", "DESPESA", "Transporte/App de transporte", null, "Uber Fictício"));
        regras.add(new Regra(3, "POSTO", "DESPESA", "Transporte/Combustível", null, "Posto Fictício"));
        regras.add(new Regra(4, "FARMACIA", "DESPESA", "Saúde", null, "Farmácia Fictícia"));
        regras.add(new Regra(5, "IFOOD", "DESPESA", "Alimentação/Delivery", null, "iFood Fictício"));
        regras.add(new Regra(6, "SALARIO", "RECEITA", "Salário", null, "Salário Fictício"));
        regras.add(new Regra(7, "NETFLIX", "DESPESA", "Assinaturas", "lua", "Netflix Fictícia"));
        regras.add(new Regra(8, "HOTEL", "DESPESA", "Viagens", null, "Hotel Fictício"));
    }

    /** As recorrências e o histórico delas: tratada toda ocorrência antes de hoje, menos a água de 3 dias atrás. */
    private void recorrenciasEOcorrencias() {
        LocalDate inicio = datas.inicio();
        LocalDate hoje = hoje();
        mensal("salario", "Salário Fictício", "8200.00", "RECEITA", "Salário", "aurora", 5, null, false, "SALARIO FICTICIO LTDA");
        mensal("aluguel", "Aluguel Fictício", "2200.00", "DESPESA", "Moradia/Aluguel", "aurora", 10, null, false, null);
        mensal("condominio", "Condomínio Fictício", "650.00", "DESPESA", "Moradia/Condomínio", "aurora", 10, null, false, null);
        mensal("luz", "Conta de luz Fictícia", "160.00", "DESPESA", "Moradia/Contas da casa", "aurora", 15, null, true,
                "ENERGIA FICTICIA SA");
        mensal("agua", "Conta de água Fictícia", "95.00", "DESPESA", "Moradia/Contas da casa", "aurora", datas.diaDaAgua(), null, true,
                "AGUA E ESGOTO FICTICIO");
        mensal("internet", "Internet Fictícia", "119.90", "DESPESA", "Moradia/Contas da casa", "aurora", 26, null, false,
                "NET FIBRA FICTICIA");
        mensal("plano", "Plano de saúde Fictício", "640.00", "DESPESA", "Saúde", "aurora", 8, null, false, "PLANO SAUDE FICTICIO");
        mensal("academia", "Academia Fictícia", "109.90", "DESPESA", "Lazer", "aurora", 28, null, false, "ACADEMIA FICTICIA");
        mensal("curso", "Curso de inglês Fictício", "210.00", "DESPESA", "Educação", "aurora", 20, hoje.minusMonths(2), false,
                "CURSO DE INGLES FICTICIO");
        mensal("clube", "Mensalidade do clube Fictício", "90.00", "DESPESA", "Lazer", "antiga", 15, null, false, null);
        mensal("netflix", "Netflix Fictícia", "39.90", "DESPESA", "Assinaturas", "lua", 18, null, false, "NETFLIX.COM");
        mensal("spotify", "Spotify Fictício", "21.90", "DESPESA", "Assinaturas", "sol", datas.diaDoSpotify(), null, false, null);
        LocalDate primeiraSexta = DatasDaDemo.sextaDaSemana(inicio).isBefore(inicio)
                ? DatasDaDemo.sextaDaSemana(inicio).plusWeeks(1) : DatasDaDemo.sextaDaSemana(inicio);
        recorrencias.add(new Recorrencia("diarista", "Diarista Fictícia", reais("160.00"), "DESPESA", "Moradia/Contas da casa",
                "aurora", null, "SEMANAL", null, primeiraSexta, null, false));
        for (LocalDate sexta = primeiraSexta; sexta.isBefore(hoje); sexta = sexta.plusWeeks(1)) {
            String lancamento = lancarDaRecorrencia("aurora", sexta, "Diarista Fictícia", reais("160.00").negate(),
                    "Moradia/Contas da casa", "DIARISTA FICTICIA");
            ocorrencias.add(new Ocorrencia("diarista", sexta.with(DayOfWeek.MONDAY), sexta, "EFETIVADA", lancamento, null));
        }
    }

    private void mensal(String ref, String descricao, String valor, String tipo, String categoria, String conta, int dia,
                        LocalDate terminaEm, boolean varia, String descricaoBanco) {
        boolean cartao = "sol".equals(conta) || "lua".equals(conta);
        LocalDate inicio = datas.inicio();
        recorrencias.add(new Recorrencia(ref, descricao, reais(valor), tipo, categoria, cartao ? null : conta, cartao ? conta : null,
                "MENSAL", dia, inicio, terminaEm, varia));
        LocalDate fimDaConta = "antiga".equals(conta) ? mes(6).atDay(20) : null;
        for (int k = 0; k <= 12; k++) {
            LocalDate data = mes(k).atDay(Math.min(dia, mes(k).lengthOfMonth()));
            boolean antes = data.isBefore(hoje());
            if (!antes || data.isBefore(inicio) || terminaEm != null && data.isAfter(terminaEm)
                    || fimDaConta != null && data.isAfter(fimDaConta)) {
                continue;
            }
            if ("agua".equals(ref) && data.equals(hoje().minusDays(3))) {
                continue;
            }
            if ("academia".equals(ref) && k == 9) {
                ocorrencias.add(new Ocorrencia(ref, mes(k).atDay(1), data, "PULADA", null, null));
                continue;
            }
            BigDecimal quanto = varia ? variar(reais(valor).subtract(reais("12.00")), k, reais("6.35")) : reais(valor);
            if (cartao) {
                String compra = compraAVista(conta, data, descricao, quanto, categoria, null);
                ocorrencias.add(new Ocorrencia(ref, mes(k).atDay(1), data, "EFETIVADA", null, compra));
            } else {
                String lancamento = lancarDaRecorrencia(conta, data, descricao, "RECEITA".equals(tipo) ? quanto : quanto.negate(),
                        categoria, descricaoBanco);
                ocorrencias.add(new Ocorrencia(ref, mes(k).atDay(1), data, "EFETIVADA", lancamento, null));
            }
        }
    }

    /** Nos meses importados (k = 10 e 11), o lançamento da recorrência vem do extrato, menos salário, aluguel e condomínio. */
    private String lancarDaRecorrencia(String conta, LocalDate data, String descricao, BigDecimal valor, String categoria,
                                       String descricaoBanco) {
        String importacao = "aurora".equals(conta) && descricaoBanco != null && !descricaoBanco.startsWith("SALARIO")
                ? importacaoDoMes(data) : null;
        return lancar(conta, data, descricao, valor, categoria, importacao, descricaoBanco);
    }

    private void doMes(int k) {
        YearMonth mes = mes(k);
        Predicate<Integer> ate = dia -> dia <= mes.lengthOfMonth() && !mes.atDay(dia).isAfter(hoje());
        boolean atual = k == 12;
        int diaDeHoje = hoje().getDayOfMonth();
        if ((12 - k) % 3 == 0) {
            lancarImportavel("aurora", mes.atDay(1), "Freelance Fictício", reais("1350.00"), "Freelance", "PIX RECEBIDO FREELANCE");
        }
        for (int dia : diasComHoje(Set.of(3, 13, 23), atual, diaDeHoje)) {
            if (ate.test(dia)) {
                lancarImportavel("aurora", mes.atDay(dia), "Mercado Bom Preço", variar(reais("168.00"), k + dia, reais("11.35")).negate(),
                        "Alimentação/Mercado", "MERCADO BOM PRECO");
            }
        }
        for (int dia : List.of(7, 20)) {
            if (ate.test(dia)) {
                lancarImportavel("aurora", mes.atDay(dia), "Restaurante Fictício", variar(reais("72.00"), k + dia, reais("6.40")).negate(),
                        "Alimentação/Restaurante", "RESTAURANTE FICTICIO");
            }
        }
        for (int dia : List.of(1, 12, 24)) {
            if (ate.test(dia)) {
                lancarImportavel("aurora", mes.atDay(dia), "iFood Fictício", variar(reais("38.00"), k + dia, reais("4.70")).negate(),
                        "Alimentação/Delivery", "IFOOD *PEDIDO");
            }
        }
        for (int dia : List.of(9, 22)) {
            if (ate.test(dia)) {
                lancarImportavel("aurora", mes.atDay(dia), "Posto Fictício", variar(reais("118.00"), k + dia, reais("9.10")).negate(),
                        "Transporte/Combustível", "POSTO ESTRELA FICTICIO");
            }
        }
        individual(k, ate, 16, "Uber Fictício", variar(reais("29.00"), k, reais("3.30")), "Transporte/App de transporte", "UBER *TRIP");
        individual(k, ate, 18, "Farmácia Fictícia", variar(reais("52.00"), k, reais("7.20")), "Saúde", "FARMACIA FICTICIA");
        individual(k, ate, 21, "Cinema Fictício", variar(reais("44.00"), k, reais("5.00")), "Lazer", "CINEMA FICTICIO");
        individual(k, ate, 25, "Livraria Fictícia", variar(reais("56.00"), k, reais("6.00")), "Educação", "LIVRARIA FICTICIA");
        individual(k, ate, 3, "Tarifa bancária Fictícia", reais("24.90"), "Impostos e taxas", "TARIFA PACOTE SERVICOS");
        individual(k, ate, 14, "Pix enviado Fictício", variar(reais("40.00"), k, reais("5.00")), null, "PIX ENVIADO");
        for (int dia : diasComHoje(Set.of(2, 9, 16, 23), atual, diaDeHoje)) {
            if (ate.test(dia)) {
                lancar("carteira", mes.atDay(dia), "Padaria Pão Quente", variar(reais("14.50"), k + dia, reais("1.50")).negate(),
                        "Alimentação", null, null);
            }
        }
        for (int dia : List.of(1, 15)) {
            if (ate.test(dia)) {
                lancar("carteira", mes.atDay(dia), "Feira Fictícia", variar(reais("72.00"), k + dia, reais("5.00")).negate(),
                        "Alimentação/Mercado", null, null);
            }
        }
        if (k >= 1) {
            lancar("investimentos", mes.atDay(1), "Rendimentos Fictícios", variar(reais("76.00"), k, reais("2.10")), "Rendimentos", null,
                    null);
        }
        if (ate.test(2)) {
            transferencia("aurora", "carteira", mes.atDay(2), reais("250.00"), "Saque para a carteira");
        }
        if (ate.test(6)) {
            transferencia("aurora", "poupanca", mes.atDay(6), reais("1200.00"), "Reserva do mês");
        }
        if (k % 2 == 0 && ate.test(7)) {
            transferencia("aurora", "investimentos", mes.atDay(7), reais("300.00"), "Aporte Fictício");
        }
        for (int dia : List.of(8, 22)) {
            if (ate.test(dia)) {
                compraAVista("sol", mes.atDay(dia), "Supermercado Atacado Fictício", variar(reais("205.00"), k + dia, reais("17.60")),
                        "Alimentação/Mercado", "ATACADO FICTICIO");
            }
        }
        if (ate.test(13)) {
            compraAVista("lua", mes.atDay(13), "Loja Fictícia", variar(reais("118.00"), k, reais("12.00")), "Compras", "LOJA FICTICIA");
        }
    }

    private static List<Integer> diasComHoje(Set<Integer> dias, boolean atual, int diaDeHoje) {
        List<Integer> todos = new ArrayList<>(dias.stream().sorted().toList());
        if (atual && !dias.contains(diaDeHoje)) {
            todos.add(diaDeHoje);
        }
        return todos;
    }

    private void individual(int k, Predicate<Integer> ate, int dia, String descricao, BigDecimal valor, String categoria,
                            String descricaoBanco) {
        if (ate.test(dia)) {
            lancarImportavel("aurora", mes(k).atDay(dia), descricao, valor.negate(), categoria, descricaoBanco);
        }
    }

    private void lancarImportavel(String conta, LocalDate data, String descricao, BigDecimal valor, String categoria,
                                  String descricaoBanco) {
        lancar(conta, data, descricao, valor, categoria, importacaoDoMes(data), descricaoBanco);
    }

    /** O extrato de outubro (k = 10, CSV) e o de novembro (k = 11, OFX) trazem os lançamentos de Banco Aurora do mês. */
    private String importacaoDoMes(LocalDate data) {
        YearMonth mes = YearMonth.from(data);
        return mes.equals(mes(10)) ? "imp-outubro" : mes.equals(mes(11)) ? "imp-novembro" : null;
    }

    private String lancar(String conta, LocalDate data, String descricao, String valor, String categoria) {
        return lancar(conta, data, descricao, reais(valor), categoria, null, null);
    }

    private String lancar(String conta, LocalDate data, String descricao, BigDecimal valor, String categoria, String importacao,
                          String descricaoBanco) {
        String ref = "l" + (++sequencia);
        String chave = null;
        String banco = null;
        if (importacao != null) {
            banco = descricaoBanco;
            chave = "imp-outubro".equals(importacao)
                    ? "CON:{}:" + sha256(data + "|" + valor.toPlainString() + "|" + TextoComparavel.chave(banco) + "|1")
                    : "ID:{}:AUR" + data.format(AAAAMMDD) + "-" + sequencia;
        }
        lancamentos.add(new Lancamento(ref, conta, data, descricao, valor, valor.signum() > 0 ? "RECEITA" : "DESPESA", categoria,
                importacao, banco, chave, null, null, null, null, null, null));
        return ref;
    }

    private void transferencia(String origem, String destino, LocalDate data, BigDecimal valor, String descricao) {
        String ref = "t" + (++sequencia);
        transferencias.add(new Transferencia(ref, data));
        lancamentos.add(new Lancamento("l" + (++sequencia), origem, data, descricao, valor.negate(), "TRANSFERENCIA", null, null, null,
                null, ref, null, null, null, null, null));
        lancamentos.add(new Lancamento("l" + (++sequencia), destino, data, descricao, valor, "TRANSFERENCIA", null, null, null, null,
                ref, null, null, null, null, null));
    }

    private BigDecimal saldoDaContaAntiga(LocalDate ate) {
        BigDecimal saldo = reais("900.00");
        for (Lancamento lancamento : lancamentos) {
            if ("antiga".equals(lancamento.conta()) && !lancamento.data().isAfter(ate)) {
                saldo = saldo.add(lancamento.valor());
            }
        }
        return saldo;
    }

    /** Uma compra em 1x, como a confirmação da recorrência no cartão e as compras do mês. */
    private String compraAVista(String cartao, LocalDate data, String descricao, BigDecimal valor, String categoria,
                                String descricaoBanco) {
        return compra(cartao, "COMPRA", data, descricao, valor, 1, categoria, descricaoBanco);
    }

    private void compraParcelada(String cartao, LocalDate data, String descricao, String total, int parcelas, String categoria) {
        compra(cartao, "COMPRA", data, descricao, reais(total), parcelas, categoria, null);
    }

    private void estorno(String cartao, LocalDate data, String descricao, String valor) {
        compra(cartao, "ESTORNO", data, descricao, reais(valor), 1, null, null);
    }

    /** As parcelas na fatura de cada mês, da 1ª à última, como o CompraService (a sobra da divisão vai na 1ª). */
    private String compra(String cartao, String tipo, LocalDate data, String descricao, BigDecimal total, int parcelas,
                          String categoria, String descricaoBanco) {
        String ref = "c" + (++sequencia);
        compras.add(new Compra(ref, cartao, tipo, data, total, parcelas, null));
        BigDecimal parcela = total.divide(BigDecimal.valueOf(parcelas), 2, RoundingMode.DOWN);
        BigDecimal primeira = total.subtract(parcela.multiply(BigDecimal.valueOf(parcelas - 1L)));
        YearMonth mes = mesDaFatura(cartao, data);
        for (int numero = 1; numero <= parcelas; numero++) {
            Fatura fatura = fatura(cartao, mes.plusMonths(numero - 1L));
            BigDecimal valor = numero == 1 ? primeira : parcela;
            boolean estorno = "ESTORNO".equals(tipo);
            lancamentos.add(new Lancamento("l" + (++sequencia), null, fatura.vencimento(), descricao, estorno ? valor : valor.negate(),
                    estorno ? "RECEITA" : "DESPESA", categoria, null, descricaoBanco, null, null, null, cartao, fatura.ref(), ref, numero));
        }
        return ref;
    }

    private Cartao cartao(String ref) {
        return cartoes.stream().filter(cartao -> cartao.ref().equals(ref)).findFirst().orElseThrow();
    }

    /** CalendarioDoCartao.mesPadrao, com os dias de 1 a 28. */
    YearMonth mesDaFatura(String cartao, LocalDate data) {
        Cartao dono = cartao(cartao);
        YearMonth mesDaData = YearMonth.from(data);
        YearMonth fechaNoMesDaData = dono.diaVencimento() > dono.diaFechamento() ? mesDaData : mesDaData.plusMonths(1);
        return data.getDayOfMonth() > dono.diaFechamento() ? fechaNoMesDaData.plusMonths(1) : fechaNoMesDaData;
    }

    /** A fatura do mês, criada na primeira parcela que cai nela (CalendarioDoCartao.padrao). */
    Fatura fatura(String cartao, YearMonth mes) {
        return faturas.computeIfAbsent(cartao + ":" + mes, chave -> {
            Cartao dono = cartao(cartao);
            YearMonth mesDoFechamento = dono.diaVencimento() > dono.diaFechamento() ? mes : mes.minusMonths(1);
            return new Fatura("f-" + chave, cartao, mes, mesDoFechamento.atDay(dono.diaFechamento()), mes.atDay(dono.diaVencimento()),
                    null);
        });
    }

    /** A fatura do Sol que venceu no mês 11 veio de um OFX: as compras do supermercado dela são importadas. */
    private void importacaoDaFatura() {
        Fatura fatura = fatura("sol", mes(11));
        List<String> doSupermercado = new ArrayList<>();
        for (Lancamento lancamento : lancamentos) {
            if (fatura.ref().equals(lancamento.fatura()) && "ATACADO FICTICIO".equals(lancamento.descricaoBanco())) {
                doSupermercado.add(lancamento.compra());
            }
        }
        LocalDate primeira = null;
        LocalDate ultima = null;
        for (int i = 0; i < compras.size(); i++) {
            Compra compra = compras.get(i);
            if (doSupermercado.contains(compra.ref())) {
                compras.set(i, new Compra(compra.ref(), compra.cartao(), compra.tipo(), compra.data(), compra.valorTotal(), 1,
                        "imp-fatura"));
                primeira = primeira == null || compra.data().isBefore(primeira) ? compra.data() : primeira;
                ultima = ultima == null || compra.data().isAfter(ultima) ? compra.data() : ultima;
            }
        }
        for (int i = 0; i < lancamentos.size(); i++) {
            Lancamento lancamento = lancamentos.get(i);
            if (doSupermercado.contains(lancamento.compra())) {
                Compra compra = compras.stream().filter(c -> c.ref().equals(lancamento.compra())).findFirst().orElseThrow();
                lancamentos.set(i, new Lancamento(lancamento.ref(), null, lancamento.data(), lancamento.descricao(), lancamento.valor(),
                        lancamento.tipo(), lancamento.categoria(), "imp-fatura", lancamento.descricaoBanco(),
                        "CID:{}:SOL" + compra.data().format(AAAAMMDD) + "-" + lancamento.ref(), null, null, lancamento.cartao(),
                        lancamento.fatura(), lancamento.compra(), lancamento.numeroParcela()));
            }
        }
        if (!doSupermercado.isEmpty()) {
            importacoes.add(new Importacao("imp-fatura", null, "sol", fatura.ref(), "OFX", "fatura-sol-" + nomeDoMes(mes(11)) + ".ofx",
                    primeira, ultima, doSupermercado.size(), 0, fatura.fechamento().plusDays(1), false));
        }
    }

    /** Toda fatura vencida antes de hoje é paga no vencimento por Banco Aurora, menos a do Sol do mês 8 (paga fora do Flux). */
    private void pagamentos() {
        for (Map.Entry<String, Fatura> entrada : new ArrayList<>(faturas.entrySet())) {
            Fatura fatura = entrada.getValue();
            if (!fatura.vencimento().isBefore(hoje())) {
                continue;
            }
            if ("sol".equals(fatura.cartao()) && fatura.mes().equals(mes(8))) {
                faturas.put(entrada.getKey(), new Fatura(fatura.ref(), fatura.cartao(), fatura.mes(), fatura.fechamento(),
                        fatura.vencimento(), fatura.vencimento()));
                continue;
            }
            BigDecimal total = totalDaFatura(fatura.ref());
            lancamentos.add(new Lancamento("l" + (++sequencia), "aurora", fatura.vencimento(),
                    "Pagamento da fatura de " + fatura.mes().format(MES_E_ANO), total.negate(), "PAGAMENTO_FATURA", null, null, null, null,
                    null, fatura.ref(), null, null, null, null));
        }
    }

    BigDecimal totalDaFatura(String fatura) {
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (Lancamento lancamento : lancamentos) {
            if (fatura.equals(lancamento.fatura())) {
                total = total.subtract(lancamento.valor());
            }
        }
        return total;
    }

    /** As quantidades do histórico: importadas são as linhas do roteiro; duplicadas, os lançamentos à mão do mês. */
    private void contarImportacoes() {
        for (int i = 0; i < importacoes.size(); i++) {
            Importacao importacao = importacoes.get(i);
            if (importacao.desfeita() || importacao.cartao() != null) {
                continue;
            }
            int importadas = (int) lancamentos.stream().filter(l -> importacao.ref().equals(l.importacao())).count();
            int duplicadas = (int) lancamentos.stream().filter(l -> "aurora".equals(l.conta()) && l.importacao() == null
                    && YearMonth.from(l.data()).equals(YearMonth.from(importacao.inicio()))).count();
            importacoes.set(i, new Importacao(importacao.ref(), importacao.conta(), null, null, importacao.formato(),
                    importacao.nomeArquivo(), importacao.inicio(), importacao.fim(), importadas, duplicadas, importacao.criadaEm(), false));
        }
    }

    /**
     * Seguro do carro: anual, na véspera do salário do mês seguinte. O valor deixa Banco Aurora negativo nesse dia, pela
     * estimativa do próprio roteiro (só o que a projeção certamente conta), com folga de R$ 500,00.
     */
    private void seguroDoCarro() {
        BigDecimal estimativa = saldoDeAuroraNaVesperaSemOSeguro();
        BigDecimal valor = arredondar(estimativa.add(reais("500.00")), 100).max(reais("3200.00"));
        recorrencias.add(new Recorrencia("seguro", "Seguro do carro Fictício", valor, "DESPESA", "Transporte", "aurora", null, "ANUAL",
                null, datas.seguroDoCarro(), null, false));
    }

    /**
     * O saldo de hoje de Banco Aurora, mais o salário ainda previsto, menos as previstas de aluguel, condomínio e plano de saúde
     * até a véspera, a água atrasada e a fatura fechada do Lua, que vence antes da véspera.
     */
    BigDecimal saldoDeAuroraNaVesperaSemOSeguro() {
        LocalDate hoje = hoje();
        LocalDate vespera = datas.seguroDoCarro();
        BigDecimal saldo = reais("3700.00");
        for (Lancamento lancamento : lancamentos) {
            if ("aurora".equals(lancamento.conta()) && !lancamento.data().isAfter(hoje)) {
                saldo = saldo.add(lancamento.valor());
            }
        }
        for (int dia : List.of(5, 8, 10)) {
            for (YearMonth mes : List.of(YearMonth.from(hoje), YearMonth.from(hoje).plusMonths(1))) {
                LocalDate data = mes.atDay(dia);
                if (!data.isBefore(hoje) && data.isBefore(vespera)) {
                    saldo = switch (dia) {
                        case 5 -> saldo.add(reais("8200.00"));
                        case 8 -> saldo.subtract(reais("640.00"));
                        default -> saldo.subtract(reais("2850.00"));
                    };
                }
            }
        }
        saldo = saldo.subtract(reais("95.00"));
        Fatura lua = faturas.get("lua:" + datas.lua().mes());
        return lua == null ? saldo : saldo.subtract(totalDaFatura(lua.ref()));
    }

    /** Outubro, novembro e o mês atual: o atual com Alimentação perto do limite e Delivery passando, pelo gasto até hoje. */
    private void orcamentos() {
        List<String> principais = List.of("Moradia", "Alimentação", "Transporte", "Saúde", "Educação", "Lazer", "Assinaturas", "Compras");
        for (int k = 10; k <= 12; k++) {
            YearMonth mes = mes(k);
            for (String principal : principais) {
                BigDecimal gasto = gasto(mes, principal);
                BigDecimal limite;
                if (k < 12) {
                    limite = arredondar(gasto.multiply(new BigDecimal("1.1")), 10).max(reais("10.00"));
                } else if ("Alimentação".equals(principal)) {
                    limite = gasto.divide(new BigDecimal("0.85"), 2, RoundingMode.CEILING);
                } else {
                    limite = arredondar(gasto.divide(new BigDecimal("0.6"), 2, RoundingMode.CEILING), 100).max(reais("100.00"));
                }
                orcamentos.add(new Orcamento(mes, principal, limite));
            }
            BigDecimal delivery = gasto(mes, "Alimentação/Delivery");
            BigDecimal limite = k < 12 ? arredondar(delivery.multiply(new BigDecimal("1.1")), 10).max(reais("10.00"))
                    : delivery.multiply(new BigDecimal("0.9")).setScale(2, RoundingMode.DOWN);
            orcamentos.add(new Orcamento(mes, "Alimentação/Delivery", limite));
        }
    }

    /** O gasto do mês na categoria e nas subcategorias dela, pela regra de Relatórios (as despesas pela data). */
    BigDecimal gasto(YearMonth mes, String categoria) {
        BigDecimal gasto = BigDecimal.ZERO.setScale(2);
        for (Lancamento lancamento : lancamentos) {
            if ("DESPESA".equals(lancamento.tipo()) && lancamento.categoria() != null && YearMonth.from(lancamento.data()).equals(mes)
                    && (lancamento.categoria().equals(categoria) || lancamento.categoria().startsWith(categoria + "/"))) {
                gasto = gasto.subtract(lancamento.valor());
            }
        }
        return gasto;
    }

    private static BigDecimal arredondar(BigDecimal valor, int passo) {
        return valor.divide(BigDecimal.valueOf(passo), 0, RoundingMode.CEILING).multiply(BigDecimal.valueOf(passo)).setScale(2);
    }

    /** Variação determinística: a base mais de 0 a 4 passos, pela posição no ciclo de 5. */
    static BigDecimal variar(BigDecimal base, int k, BigDecimal passo) {
        return base.add(passo.multiply(BigDecimal.valueOf(Math.floorMod(k * 3 + 1, 5)))).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal reais(String valor) {
        return new BigDecimal(valor).setScale(2);
    }

    static String nomeDoMes(YearMonth mes) {
        return mes.format(MES);
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
