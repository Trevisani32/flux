package com.flux.demo.interno;

import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.flux.compartilhado.texto.TextoComparavel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava o roteiro por SQL em lote, na transação que criou o usuário (Fatia 08a, decisão 4). Os ids saem das sequências das
 * tabelas antes dos INSERT (OVERRIDING SYSTEM VALUE): o roteiro liga as linhas em memória e cada tabela vai num lote só.
 * Os tipos vão em cada lote: sem eles, cada nulo pediria ao driver o tipo do parâmetro.
 */
@Component
class GravacaoDaDemo {

    static final String IDS = "SELECT nextval(pg_get_serial_sequence(?, 'id')) FROM generate_series(1, ?)";
    static final String CATEGORIAS_DO_USUARIO = """
            SELECT c.id, c.nome, m.nome AS mae FROM categorias c LEFT JOIN categorias m ON m.id = c.categoria_mae_id
            WHERE c.usuario_id = ?""";
    static final String CONTA = """
            INSERT INTO contas (id, usuario_id, nome, nome_chave, tipo, saldo_inicial, data_saldo_inicial, cor, arquivada_em,
                                criada_em, atualizada_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String CATEGORIA = """
            INSERT INTO categorias (id, usuario_id, natureza, categoria_mae_id, nome, nome_chave, arquivada_em, criada_em,
                                    atualizada_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, 'DESPESA', NULL, ?, ?, ?, ?, ?)""";
    static final String CARTAO = """
            INSERT INTO cartoes (id, usuario_id, nome, nome_chave, limite, dia_fechamento, dia_vencimento, conta_pagamento_id, cor,
                                 criado_em, atualizado_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String FATURA = """
            INSERT INTO faturas (id, usuario_id, cartao_id, mes_referencia, data_fechamento, data_vencimento, fechamento_normal,
                                 criada_em, paga_fora_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String IMPORTACAO = """
            INSERT INTO importacoes (id, usuario_id, conta_id, cartao_id, fatura_id, formato, nome_arquivo, hash_arquivo, data_inicio,
                                     data_fim, lidas, importadas, duplicadas, anteriores, fora, desmarcadas, criada_em, desfeita_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, ?, ?)""";
    static final String COMPRA = """
            INSERT INTO compras (id, usuario_id, cartao_id, tipo, data_compra, valor_total, parcelas, parcela_inicial, importacao_id,
                                 criada_em, atualizada_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?)""";
    static final String TRANSFERENCIA = """
            INSERT INTO transferencias (id, usuario_id, criada_em) OVERRIDING SYSTEM VALUE VALUES (?, ?, ?)""";
    static final String LANCAMENTO = """
            INSERT INTO lancamentos (id, usuario_id, conta_id, data, descricao, descricao_chave, valor, tipo, categoria_id, origem,
                                     transferencia_id, importacao_id, chave_importacao, descricao_banco, cartao_id, fatura_id,
                                     compra_id, numero_parcela, fatura_paga_id, criado_em, atualizado_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String PERFIL_CSV = """
            INSERT INTO perfis_csv (usuario_id, conta_id, cartao_id, separador, linhas_de_cabecalho, coluna_data, formato_data,
                                    coluna_descricao, coluna_valor, separador_decimal, compras_positivas, atualizado_em)
            VALUES (?, ?, ?, 'PONTO_E_VIRGULA', 1, 1, 'DD_MM_AAAA', 2, 3, 'VIRGULA', ?, ?)""";
    static final String REGRA = """
            INSERT INTO regras_categorizacao (usuario_id, posicao, condicao, texto, texto_chave, natureza, categoria_id, cartao_id,
                                              descricao, criada_em, atualizada_em)
            VALUES (?, ?, 'CONTEM', ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String RECORRENCIA = """
            INSERT INTO recorrencias (id, usuario_id, descricao, valor, tipo, categoria_id, conta_id, cartao_id, frequencia, dia_do_mes,
                                      comeca_em, termina_em, valor_varia, ocorrencias_desde, criada_em, atualizada_em)
            OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String OCORRENCIA = """
            INSERT INTO ocorrencias_tratadas (usuario_id, recorrencia_id, periodo, data_prevista, situacao, lancamento_id, compra_id,
                                              tratada_em)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""";
    static final String ORCAMENTO = """
            INSERT INTO orcamentos (usuario_id, mes, categoria_id, limite, criado_em, atualizado_em) VALUES (?, ?, ?, ?, ?, ?)""";

    private static final int ID = Types.BIGINT;
    private static final int DATA = Types.DATE;
    private static final int TEXTO = Types.VARCHAR;
    private static final int DINHEIRO = Types.NUMERIC;
    private static final int INSTANTE = Types.TIMESTAMP_WITH_TIMEZONE;
    private static final int INTEIRO = Types.INTEGER;
    private static final int BOOLEANO = Types.BOOLEAN;

    private final JdbcTemplate jdbc;

    GravacaoDaDemo(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void gravar(long usuarioId, RoteiroDaDemo roteiro, Instant agora, ZoneId fuso) {
        Gravacao gravacao = new Gravacao(usuarioId, agora, fuso);
        gravacao.tudo(roteiro);
    }

    private final class Gravacao {

        private final long usuario;
        private final Instant agora;
        private final ZoneId fuso;
        private final Map<String, Long> ids = new HashMap<>();
        private final Map<String, Long> categorias = new HashMap<>();

        Gravacao(long usuario, Instant agora, ZoneId fuso) {
            this.usuario = usuario;
            this.agora = agora;
            this.fuso = fuso;
        }

        void tudo(RoteiroDaDemo roteiro) {
            LocalDate inicio = roteiro.datas.inicio();
            jdbc.query(CATEGORIAS_DO_USUARIO, linha -> {
                String mae = linha.getString("mae");
                categorias.put(mae == null ? linha.getString("nome") : mae + "/" + linha.getString("nome"), linha.getLong("id"));
            }, usuario);
            reservar("contas", roteiro.contas.stream().map(RoteiroDaDemo.Conta::ref).toList());
            reservar("categorias", roteiro.categorias.stream().map(RoteiroDaDemo.Categoria::ref).toList());
            roteiro.categorias.forEach(categoria -> categorias.put(categoria.nome(), ids.get(categoria.ref())));
            reservar("cartoes", roteiro.cartoes.stream().map(RoteiroDaDemo.Cartao::ref).toList());
            reservar("faturas", roteiro.faturas.values().stream().map(RoteiroDaDemo.Fatura::ref).toList());
            reservar("importacoes", roteiro.importacoes.stream().map(RoteiroDaDemo.Importacao::ref).toList());
            reservar("compras", roteiro.compras.stream().map(RoteiroDaDemo.Compra::ref).toList());
            reservar("transferencias", roteiro.transferencias.stream().map(RoteiroDaDemo.Transferencia::ref).toList());
            reservar("lancamentos", roteiro.lancamentos.stream().map(RoteiroDaDemo.Lancamento::ref).toList());
            reservar("recorrencias", roteiro.recorrencias.stream().map(RoteiroDaDemo.Recorrencia::ref).toList());

            List<Object[]> linhas = new ArrayList<>();
            for (RoteiroDaDemo.Conta conta : roteiro.contas) {
                linhas.add(new Object[] {ids.get(conta.ref()), usuario, conta.nome(), TextoComparavel.chave(conta.nome()), conta.tipo(),
                        conta.saldoInicial(), inicio, conta.cor(), instante(conta.arquivadaEm()), instante(inicio), instante(inicio)});
            }
            lote(CONTA, linhas, ID, ID, TEXTO, TEXTO, TEXTO, DINHEIRO, DATA, TEXTO, INSTANTE, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Categoria categoria : roteiro.categorias) {
                linhas.add(new Object[] {ids.get(categoria.ref()), usuario, categoria.nome(), TextoComparavel.chave(categoria.nome()),
                        instante(categoria.arquivadaEm()), instante(categoria.criadaEm()), instante(categoria.criadaEm())});
            }
            lote(CATEGORIA, linhas, ID, ID, TEXTO, TEXTO, INSTANTE, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Cartao cartao : roteiro.cartoes) {
                linhas.add(new Object[] {ids.get(cartao.ref()), usuario, cartao.nome(), TextoComparavel.chave(cartao.nome()),
                        cartao.limite(), cartao.diaFechamento(), cartao.diaVencimento(), ids.get("aurora"), cartao.cor(), instante(inicio),
                        instante(inicio)});
            }
            lote(CARTAO, linhas, ID, ID, TEXTO, TEXTO, DINHEIRO, INTEIRO, INTEIRO, ID, TEXTO, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Fatura fatura : roteiro.faturas.values()) {
                linhas.add(new Object[] {ids.get(fatura.ref()), usuario, ids.get(fatura.cartao()), fatura.mes().atDay(1),
                        fatura.fechamento(), fatura.vencimento(), fatura.fechamento(), instante(fatura.fechamento().minusMonths(1)),
                        instante(fatura.pagaForaEm())});
            }
            lote(FATURA, linhas, ID, ID, ID, DATA, DATA, DATA, DATA, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Importacao importacao : roteiro.importacoes) {
                OffsetDateTime criada = instante(importacao.criadaEm());
                linhas.add(new Object[] {ids.get(importacao.ref()), usuario, ids.get(importacao.conta()), ids.get(importacao.cartao()),
                        ids.get(importacao.fatura()), importacao.formato(), importacao.nomeArquivo(),
                        RoteiroDaDemo.sha256("flux-demo|" + importacao.nomeArquivo()), importacao.inicio(), importacao.fim(),
                        importacao.importadas() + importacao.duplicadas(), importacao.importadas(), importacao.duplicadas(), criada,
                        importacao.desfeita() ? criada.plusMinutes(5) : null});
            }
            lote(IMPORTACAO, linhas, ID, ID, ID, ID, ID, TEXTO, TEXTO, TEXTO, DATA, DATA, INTEIRO, INTEIRO, INTEIRO, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Compra compra : roteiro.compras) {
                linhas.add(new Object[] {ids.get(compra.ref()), usuario, ids.get(compra.cartao()), compra.tipo(), compra.data(),
                        compra.valorTotal(), compra.parcelas(), ids.get(compra.importacao()), instante(compra.data()),
                        instante(compra.data())});
            }
            lote(COMPRA, linhas, ID, ID, ID, TEXTO, DATA, DINHEIRO, INTEIRO, ID, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Transferencia transferencia : roteiro.transferencias) {
                linhas.add(new Object[] {ids.get(transferencia.ref()), usuario, instante(transferencia.data())});
            }
            lote(TRANSFERENCIA, linhas, ID, ID, INSTANTE);
            for (RoteiroDaDemo.Lancamento lancamento : roteiro.lancamentos) {
                boolean importado = lancamento.importacao() != null;
                String dono = lancamento.conta() != null ? lancamento.conta() : lancamento.cartao();
                linhas.add(new Object[] {ids.get(lancamento.ref()), usuario, ids.get(lancamento.conta()), lancamento.data(),
                        lancamento.descricao(), TextoComparavel.chave(lancamento.descricao()), lancamento.valor(), lancamento.tipo(),
                        categoria(lancamento.categoria()), importado ? "IMPORTADO" : "MANUAL", ids.get(lancamento.transferencia()),
                        ids.get(lancamento.importacao()), importado ? lancamento.chave().replace("{}", ids.get(dono).toString()) : null,
                        importado ? lancamento.descricaoBanco() : null, ids.get(lancamento.cartao()), ids.get(lancamento.fatura()),
                        ids.get(lancamento.compra()), lancamento.numeroParcela(), ids.get(lancamento.faturaPaga()),
                        instante(lancamento.data()), instante(lancamento.data())});
            }
            lote(LANCAMENTO, linhas, ID, ID, ID, DATA, TEXTO, TEXTO, DINHEIRO, TEXTO, ID, TEXTO, ID, ID, TEXTO, TEXTO, ID, ID, ID,
                    INTEIRO, ID, INSTANTE, INSTANTE);
            OffsetDateTime perfilSalvo = instante(roteiro.mes(11).atDay(1));
            for (RoteiroDaDemo.PerfilCsv perfil : roteiro.perfis) {
                linhas.add(new Object[] {usuario, ids.get(perfil.conta()), ids.get(perfil.cartao()), perfil.cartao() != null, perfilSalvo});
            }
            lote(PERFIL_CSV, linhas, ID, ID, ID, BOOLEANO, INSTANTE);
            for (RoteiroDaDemo.Regra regra : roteiro.regras) {
                linhas.add(new Object[] {usuario, regra.posicao(), regra.texto(), TextoComparavel.chave(regra.texto()),
                        regra.natureza(), categoria(regra.categoria()), ids.get(regra.cartao()), regra.descricao(), instante(inicio),
                        instante(inicio)});
            }
            lote(REGRA, linhas, ID, INTEIRO, TEXTO, TEXTO, TEXTO, ID, ID, TEXTO, INSTANTE, INSTANTE);
            for (RoteiroDaDemo.Recorrencia recorrencia : roteiro.recorrencias) {
                linhas.add(new Object[] {ids.get(recorrencia.ref()), usuario, recorrencia.descricao(), recorrencia.valor(),
                        recorrencia.tipo(), categoria(recorrencia.categoria()), ids.get(recorrencia.conta()), ids.get(recorrencia.cartao()),
                        recorrencia.frequencia(), recorrencia.dia(), recorrencia.comecaEm(), recorrencia.terminaEm(),
                        recorrencia.valorVaria(), inicio, instante(inicio), instante(inicio)});
            }
            lote(RECORRENCIA, linhas, ID, ID, TEXTO, DINHEIRO, TEXTO, ID, ID, ID, TEXTO, INTEIRO, DATA, DATA, BOOLEANO, DATA, INSTANTE,
                    INSTANTE);
            for (RoteiroDaDemo.Ocorrencia ocorrencia : roteiro.ocorrencias) {
                linhas.add(new Object[] {usuario, ids.get(ocorrencia.recorrencia()), ocorrencia.periodo(), ocorrencia.dataPrevista(),
                        ocorrencia.situacao(), ids.get(ocorrencia.lancamento()), ids.get(ocorrencia.compra()),
                        instante(ocorrencia.dataPrevista())});
            }
            lote(OCORRENCIA, linhas, ID, ID, DATA, DATA, TEXTO, ID, ID, INSTANTE);
            for (RoteiroDaDemo.Orcamento orcamento : roteiro.orcamentos) {
                OffsetDateTime criado = instante(orcamento.mes().atDay(1));
                linhas.add(new Object[] {usuario, orcamento.mes().atDay(1), categoria(orcamento.categoria()), orcamento.limite(), criado,
                        criado});
            }
            lote(ORCAMENTO, linhas, ID, DATA, ID, DINHEIRO, INSTANTE, INSTANTE);
        }

        private void reservar(String tabela, List<String> refs) {
            List<Long> novos = refs.isEmpty() ? List.of() : jdbc.queryForList(IDS, Long.class, tabela, refs.size());
            for (int i = 0; i < refs.size(); i++) {
                ids.put(refs.get(i), novos.get(i));
            }
        }

        private Long categoria(String caminho) {
            if (caminho == null) {
                return null;
            }
            Long id = categorias.get(caminho);
            if (id == null) {
                throw new IllegalStateException("Categoria do roteiro sem id: " + caminho);
            }
            return id;
        }

        /** Meio-dia de São Paulo na data, nunca depois de agora. */
        private OffsetDateTime instante(LocalDate data) {
            if (data == null) {
                return null;
            }
            Instant meioDia = data.atTime(12, 0).atZone(fuso).toInstant();
            return OffsetDateTime.ofInstant(meioDia.isAfter(agora) ? agora : meioDia, ZoneOffset.UTC);
        }

        private void lote(String sql, List<Object[]> linhas, int... tipos) {
            if (!linhas.isEmpty()) {
                jdbc.batchUpdate(sql, linhas, tipos);
            }
            linhas.clear();
        }
    }
}
