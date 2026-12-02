package com.flux.orcamento.interno;

import java.util.ArrayList;
import java.util.List;

import com.flux.recorrencias.interno.RecorrenciasBase;
import com.flux.suporte.ApiDeTeste;
import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.flux.suporte.ApiDeTeste.lancamento;
import static com.flux.suporte.ApiDeTeste.transferencia;
import static org.assertj.core.api.Assertions.assertThat;

abstract class OrcamentoBase extends RecorrenciasBase {

    static final String LIMITES_DE_NOVEMBRO = "Compras=600.00; Alimentação=1500.00; Delivery=200.00; Assinaturas=300.00; "
            + "Moradia=2600.00; Saúde=600.00; Transporte=800.00; Educação=450.00; Lazer=400.00";

    private final JsonMapper jsonExato = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    JsonNode exato(MvcTestResult resposta) {
        return jsonExato.readTree(ApiDeTeste.texto(resposta));
    }

    JsonNode orcamento(UsuarioDeTeste usuario, String mes) {
        MvcTestResult resposta = api.get(usuario, "/api/orcamento?mes=" + mes);
        assertThat(resposta).hasStatusOk();
        return exato(resposta);
    }

    /** "Moradia=2600.00; Delivery=200.00" vira o corpo do PUT, com os ids lidos pelo nome. */
    String limites(UsuarioDeTeste usuario, String limites) {
        List<String> itens = new ArrayList<>();
        if (!limites.isBlank()) {
            for (String par : limites.split("; ")) {
                String[] partes = par.split("=");
                itens.add("{\"categoriaId\":" + idDaCategoria(usuario, partes[0]) + ",\"limite\":" + partes[1] + "}");
            }
        }
        return "{\"limites\":[" + String.join(",", itens) + "]}";
    }

    MvcTestResult salvar(UsuarioDeTeste usuario, String mes, String limites) {
        return api.put(usuario, "/api/orcamento/limites?mes=" + mes, limites(usuario, limites));
    }

    /** "{nome} {limite} {gasto} {previsto} {percentual} {nivel} {sobra} {passou} {passaComPrevisto}", com "-" no nulo. */
    static List<String> linhas(JsonNode linhas) {
        return linhas.valueStream().map(OrcamentoBase::linha).toList();
    }

    static String linha(JsonNode linha) {
        String nome = linha.get("nomeDaPrincipal").isNull() ? linha.get("nome").asString()
                : linha.get("nomeDaPrincipal").asString() + " › " + linha.get("nome").asString();
        return String.join(" ", nome + (linha.get("arquivada").asBoolean() ? " (arquivada)" : ""), texto(linha.get("limite")),
                texto(linha.get("gasto")), texto(linha.get("previsto")), texto(linha.get("percentual")), texto(linha.get("nivel")),
                texto(linha.get("sobra")), texto(linha.get("passou")), texto(linha.get("passaComPrevisto")));
    }

    /** "{limites} {orcado} {gasto} {previsto} {percentual} {nivel} {sobra} {passou} {passaComPrevisto} {perto} {acima}". */
    static String resumo(JsonNode resumo) {
        return String.join(" ", resumo.get("limites").asString(), texto(resumo.get("orcado")), texto(resumo.get("gasto")),
                texto(resumo.get("previsto")), texto(resumo.get("percentual")), texto(resumo.get("nivel")), texto(resumo.get("sobra")),
                texto(resumo.get("passou")), texto(resumo.get("passaComPrevisto")), resumo.get("perto").asString(),
                resumo.get("acima").asString());
    }

    /** "{nome} {valor}" de cada item de fora, com " (arquivada)". */
    static List<String> fora(JsonNode fora) {
        return fora.get("categorias").valueStream().map(item -> item.get("nome").asString()
                + (item.get("arquivada").asBoolean() ? " (arquivada)" : "") + " " + texto(item.get("valor"))).toList();
    }

    static String texto(JsonNode valor) {
        if (valor == null || valor.isNull()) {
            return "-";
        }
        return valor.isNumber() ? valor.decimalValue().toPlainString() : valor.asString();
    }

    /**
     * O exemplo da 07a (hoje 25/11/2026) com as despesas de novembro: R$ 7.268,35, das quais R$ 350,00 fora do
     * orçamento (Sem categoria e Impostos e taxas, arquivada), e os 9 limites de novembro.
     */
    Exemplo montarNovembro(UsuarioDeTeste usuario) {
        Exemplo exemplo = montarOExemplo(usuario);
        long horizonte = exemplo.bancoHorizonte();
        despesa(usuario, "930.20", "2026-11-04", "Mercado Fictício", horizonte, "Mercado");
        despesa(usuario, "412.15", "2026-11-07", "Restaurante Fictício", horizonte, "Restaurante");
        despesa(usuario, "150.00", "2026-11-08", "Delivery Fictício 1", horizonte, "Delivery");
        despesa(usuario, "100.00", "2026-11-15", "Delivery Fictício 2", horizonte, "Delivery");
        despesa(usuario, "50.00", "2026-11-09", "Feira Fictícia", horizonte, "Alimentação");
        despesa(usuario, "1850.00", "2026-11-01", "Aluguel de novembro", horizonte, "Aluguel");
        despesa(usuario, "420.00", "2026-11-05", "Condomínio de novembro", horizonte, "Condomínio");
        despesa(usuario, "210.00", "2026-11-10", "Gás Fictício", horizonte, "Contas da casa");
        despesa(usuario, "540.00", "2026-11-12", "Dentista Fictício", horizonte, "Saúde");
        despesa(usuario, "712.40", "2026-11-13", "Revisão do carro", horizonte, "Transporte");
        despesa(usuario, "214.00", "2026-11-28", "Show Fictício", horizonte, "Lazer");
        despesa(usuario, "252.00", "2026-11-16", "Saque Fictício", horizonte, null);
        despesa(usuario, "98.00", "2026-11-17", "Taxa Fictícia", horizonte, "Impostos e taxas");
        despesa(usuario, "589.90", "2026-11-18", "Loja de roupas", horizonte, "Compras");
        despesa(usuario, "200.00", "2026-11-19", "Jornal Fictício", horizonte, "Assinaturas");
        assertThat(api.post(usuario, "/api/compras", compra(exemplo.cartaoHorizonte(), "2026-11-02", "Loja Fictícia 3x", "300.00", 3,
                1, idDaCategoria(usuario, "Compras")))).hasStatus(201);
        assertThat(api.post(usuario, "/api/compras", compra(exemplo.cartaoLua(), "2026-10-20", "Revista Fictícia", "89.70", 1, 1,
                idDaCategoria(usuario, "Assinaturas")))).hasStatus(201);
        assertThat(api.post(usuario, "/api/estornos", estorno(exemplo.cartaoHorizonte(), "2026-11-01", "Estorno Fictício", "25.00",
                idDaCategoria(usuario, "Reembolsos")))).hasStatus(201);
        assertThat(api.post(usuario, "/api/transferencias", transferencia("500.00", "2026-11-03", horizonte, exemplo.bancoAurora(), null)))
                .hasStatus(201);
        assertThat(api.post(usuario, "/api/cartoes/{id}/faturas/{mes}/pagamentos", "{\"contaId\":" + horizonte
                + ",\"data\":\"2026-11-05\",\"valor\":89.70,\"observacao\":null}", exemplo.cartaoLua(), "2026-11")).hasStatus(201);
        long ignorado = importado(usuario, horizonte, "2026-11-20", "-40.00", "IGNORADO FICT");
        assertThat(api.delete(usuario, "/api/lancamentos/{id}", ignorado)).hasStatus(204);
        assertThat(api.acao(usuario, "/api/categorias/{id}/arquivar", idDaCategoria(usuario, "Impostos e taxas"))).hasStatus(200);
        assertThat(salvar(usuario, "2026-11", LIMITES_DE_NOVEMBRO)).hasStatus(204);
        return exemplo;
    }

    void despesa(UsuarioDeTeste usuario, String valor, String data, String descricao, long contaId, String categoria) {
        assertThat(api.post(usuario, "/api/lancamentos", lancamento("DESPESA", valor, data, descricao, contaId,
                categoria == null ? null : idDaCategoria(usuario, categoria)))).hasStatus(201);
    }
}
