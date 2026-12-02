package com.flux.orcamento.interno;

import java.util.List;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static com.flux.suporte.ApiDeTeste.categoria;
import static org.assertj.core.api.Assertions.assertThat;

class OrcamentoIT extends OrcamentoBase {

    @Test
    void novembroComNoveLimites() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);

        JsonNode novembro = orcamento(usuario, "2026-11");

        assertThat(List.of(novembro.get("mes").asString(), novembro.get("mesAtual").asString(), novembro.get("primeiroMes").asString(),
                novembro.get("ultimoMes").asString(), novembro.get("editavel").asString())).containsExactly("2026-11", "2026-11", "2026-10",
                "2027-11", "true");
        assertThat(resumo(novembro.get("resumo"))).isEqualTo("9 7250.00 6918.35 686.10 95.4 PERTO 331.65 0.00 354.45 4 2");
        assertThat(linhas(novembro.get("categorias"))).containsExactly(
                "Compras 600.00 689.90 0.00 115.0 PASSOU 0.00 89.90 -",
                "Alimentação 1500.00 1642.35 0.00 109.5 PASSOU 0.00 142.35 -",
                "Assinaturas 300.00 289.70 0.00 96.6 PERTO 10.30 0.00 -",
                "Moradia 2600.00 2480.00 586.20 95.4 PERTO 120.00 0.00 466.20",
                "Saúde 600.00 540.00 99.90 90.0 PERTO 60.00 0.00 39.90",
                "Transporte 800.00 712.40 0.00 89.1 PERTO 87.60 0.00 -",
                "Educação 450.00 350.00 0.00 77.8 DENTRO 100.00 0.00 -",
                "Lazer 400.00 214.00 0.00 53.5 DENTRO 186.00 0.00 -");
        assertThat(linhas(novembro.get("categorias").get(1).get("subcategorias"))).containsExactly(
                "Delivery 200.00 250.00 0.00 125.0 PASSOU 0.00 50.00 -",
                "Mercado - 930.20 0.00 - - - - -",
                "Restaurante - 412.15 0.00 - - - - -",
                "Direto em Alimentação - 50.00 0.00 - - - - -");
        assertThat(linhas(novembro.get("categorias").get(3).get("subcategorias"))).containsExactly(
                "Aluguel - 1850.00 0.00 - - - - -",
                "Condomínio - 420.00 0.00 - - - - -",
                "Contas da casa - 210.00 406.20 - - - - -",
                "Direto em Moradia - 0.00 180.00 - - - - -");
        assertThat(novembro.get("categorias").get(3).get("subcategorias").get(3).get("direto").asBoolean()).isTrue();
        assertThat(novembro.get("categorias").get(3).get("subcategorias").get(3).get("id").asLong())
                .isEqualTo(idDaCategoria(usuario, "Moradia"));
        for (int i : new int[] {0, 2, 4, 5, 6, 7}) {
            assertThat(novembro.get("categorias").get(i).get("subcategorias").size()).isZero();
        }
        assertThat(fora(novembro.get("fora"))).containsExactly("Sem categoria 252.00", "Impostos e taxas (arquivada) 98.00");
        assertThat(texto(novembro.get("fora").get("total"))).isEqualTo("350.00");
        assertThat(novembro.get("fora").get("categorias").get(0).get("id").isNull()).isTrue();
        assertThat(texto(novembro.get("despesasDoMes"))).isEqualTo("7268.35");
        assertThat(novembro.get("copia").isNull()).isTrue();

        JsonNode relatorio = exato(api.get(usuario, "/api/relatorios/mes?mes=2026-11"));
        assertThat(texto(relatorio.get("despesas").get("valor"))).isEqualTo("7268.35");
    }

    @Test
    void dezembroCopiadoDeNovembroComOPrevistoDoMes() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);

        JsonNode antes = orcamento(usuario, "2026-12");
        assertThat(antes.get("resumo").isNull()).isTrue();
        assertThat(antes.get("categorias").size()).isZero();
        assertThat(List.of(antes.get("copia").get("mes").asString(), antes.get("copia").get("limites").asString(),
                texto(antes.get("copia").get("orcado")), antes.get("copia").get("arquivadas").asString()))
                .containsExactly("2026-11", "9", "7250.00", "0");
        assertThat(fora(antes.get("fora"))).containsExactly("Compras 100.00");
        JsonNode janeiroAntes = orcamento(usuario, "2027-01");
        assertThat(List.of(janeiroAntes.get("copia").get("mes").asString(), janeiroAntes.get("copia").get("limites").asString(),
                texto(janeiroAntes.get("copia").get("orcado")), janeiroAntes.get("copia").get("arquivadas").asString()))
                .containsExactly("2026-11", "9", "7250.00", "0");

        JsonNode copia = exato(api.acao(usuario, "/api/orcamento/copia?mes=2026-12"));
        assertThat(List.of(copia.get("de").asString(), copia.get("limites").asString(), copia.get("arquivadas").asString()))
                .containsExactly("2026-11", "9", "0");
        assertThat(api.acao(usuario, "/api/orcamento/copia?mes=2026-12")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Este mês já tem orçamento. Edite os limites.");

        JsonNode dezembro = orcamento(usuario, "2026-12");
        assertThat(resumo(dezembro.get("resumo"))).isEqualTo("9 7250.00 100.00 4508.00 1.4 DENTRO 7150.00 0.00 - 0 0");
        assertThat(linhas(dezembro.get("categorias"))).containsExactly(
                "Compras 600.00 100.00 0.00 16.7 DENTRO 500.00 0.00 -",
                "Alimentação 1500.00 0.00 0.00 0.0 DENTRO 1500.00 0.00 -",
                "Assinaturas 300.00 0.00 21.90 0.0 DENTRO 300.00 0.00 -",
                "Educação 450.00 0.00 350.00 0.0 DENTRO 450.00 0.00 -",
                "Lazer 400.00 0.00 0.00 0.0 DENTRO 400.00 0.00 -",
                "Moradia 2600.00 0.00 3396.20 0.0 DENTRO 2600.00 0.00 796.20",
                "Saúde 600.00 0.00 739.90 0.0 DENTRO 600.00 0.00 139.90",
                "Transporte 800.00 0.00 0.00 0.0 DENTRO 800.00 0.00 -");
        assertThat(linhas(dezembro.get("categorias").get(1).get("subcategorias")))
                .containsExactly("Delivery 200.00 0.00 0.00 0.0 DENTRO 200.00 0.00 -");
        assertThat(linhas(dezembro.get("categorias").get(5).get("subcategorias"))).containsExactly(
                "Aluguel - 0.00 1850.00 - - - - -",
                "Direto em Moradia - 0.00 720.00 - - - - -",
                "Condomínio - 0.00 420.00 - - - - -",
                "Contas da casa - 0.00 406.20 - - - - -");
        assertThat(fora(dezembro.get("fora"))).isEmpty();
        assertThat(texto(dezembro.get("fora").get("total"))).isEqualTo("0.00");
        assertThat(texto(dezembro.get("despesasDoMes"))).isEqualTo("100.00");

        JsonNode janeiro = orcamento(usuario, "2027-01");
        assertThat(List.of(janeiro.get("copia").get("mes").asString(), janeiro.get("copia").get("limites").asString(),
                texto(janeiro.get("copia").get("orcado")), janeiro.get("copia").get("arquivadas").asString()))
                .containsExactly("2026-12", "9", "7250.00", "0");
    }

    @Test
    void oPrevistoDoCartaoContaNoMesDaFatura() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);
        assertThat(salvar(usuario, "2027-01", "Assinaturas=100.00")).hasStatus(204);

        JsonNode janeiro = orcamento(usuario, "2027-01");

        assertThat(linhas(janeiro.get("categorias"))).containsExactly("Assinaturas 100.00 0.00 77.80 0.0 DENTRO 100.00 0.00 -");
        assertThat(fora(janeiro.get("fora"))).containsExactly("Compras 100.00");
    }

    @Test
    void aCopiaDeixaACategoriaArquivadaDeFora() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);
        assertThat(api.acao(usuario, "/api/categorias/{id}/arquivar", idDaCategoria(usuario, "Lazer"))).hasStatus(200);

        JsonNode antes = orcamento(usuario, "2026-12");
        assertThat(List.of(antes.get("copia").get("mes").asString(), antes.get("copia").get("limites").asString(),
                texto(antes.get("copia").get("orcado")), antes.get("copia").get("arquivadas").asString()))
                .containsExactly("2026-11", "8", "6850.00", "1");
        JsonNode copia = exato(api.acao(usuario, "/api/orcamento/copia?mes=2026-12"));
        assertThat(List.of(copia.get("de").asString(), copia.get("limites").asString(), copia.get("arquivadas").asString()))
                .containsExactly("2026-11", "8", "1");
        assertThat(resumo(orcamento(usuario, "2026-12").get("resumo"))).isEqualTo("8 6850.00 100.00 4508.00 1.5 DENTRO 6750.00 0.00 - 0 0");
        assertThat(linhas(orcamento(usuario, "2026-11").get("categorias"))).containsExactly(
                "Compras 600.00 689.90 0.00 115.0 PASSOU 0.00 89.90 -",
                "Alimentação 1500.00 1642.35 0.00 109.5 PASSOU 0.00 142.35 -",
                "Assinaturas 300.00 289.70 0.00 96.6 PERTO 10.30 0.00 -",
                "Moradia 2600.00 2480.00 586.20 95.4 PERTO 120.00 0.00 466.20",
                "Saúde 600.00 540.00 99.90 90.0 PERTO 60.00 0.00 39.90",
                "Transporte 800.00 712.40 0.00 89.1 PERTO 87.60 0.00 -",
                "Educação 450.00 350.00 0.00 77.8 DENTRO 100.00 0.00 -",
                "Lazer (arquivada) 400.00 214.00 0.00 53.5 DENTRO 186.00 0.00 -");
        assertThat(salvar(usuario, "2026-12", "Lazer=400.00")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Escolha uma categoria ativa.");
    }

    @Test
    void sohOMesAtualEOsDozeSeguintesMudam() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);
        jdbc.update("insert into orcamentos (usuario_id, mes, categoria_id, limite) values (?, '2026-08-01', ?, 500.00)", usuario.id(),
                idDaCategoria(usuario, "Lazer"));

        assertThat(List.of(mesMostrado(usuario, "2026-07"), mesMostrado(usuario, "2026-08"), mesMostrado(usuario, "2027-11"),
                mesMostrado(usuario, "2027-12"))).containsExactly("2026-11", "2026-08", "2027-11", "2026-11");
        JsonNode agosto = orcamento(usuario, "2026-08");
        assertThat(List.of(agosto.get("primeiroMes").asString(), agosto.get("editavel").asString(), agosto.get("copia").isNull() + ""))
                .containsExactly("2026-08", "false", "true");
        assertThat(linhas(agosto.get("categorias"))).containsExactly("Lazer 500.00 0.00 0.00 0.0 DENTRO 500.00 0.00 -");
        JsonNode outubro = orcamento(usuario, "2026-10");
        assertThat(List.of(outubro.get("editavel").asString(), outubro.get("copia").isNull() + "")).containsExactly("false", "true");
        assertThat(api.get(usuario, "/api/orcamento?mes=11-2026")).hasStatus(400);

        for (String mes : List.of("2026-10", "2026-08")) {
            assertThat(salvar(usuario, mes, "Lazer=1.00")).hasStatus(422).bodyJson().extractingPath("detail")
                    .isEqualTo("Os meses que já passaram não mudam.");
            assertThat(api.acao(usuario, "/api/orcamento/copia?mes=" + mes)).hasStatus(422).bodyJson().extractingPath("detail")
                    .isEqualTo("Os meses que já passaram não mudam.");
            assertThat(api.get(usuario, "/api/orcamento/limites?mes=" + mes)).hasStatus(422).bodyJson().extractingPath("detail")
                    .isEqualTo("Os meses que já passaram não mudam.");
        }
        assertThat(salvar(usuario, "2027-12", "Lazer=1.00")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("O orçamento vai até novembro de 2027.");
        assertThat(api.acao(usuario, "/api/orcamento/copia?mes=2027-12")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("O orçamento vai até novembro de 2027.");
        assertThat(api.get(usuario, "/api/orcamento/limites?mes=2027-12")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("O orçamento vai até novembro de 2027.");
        assertThat(salvar(usuario, "2027-11", "Lazer=1.00")).hasStatus(204);
        assertThat(jdbc.queryForList("select to_char(mes, 'YYYY-MM') || ' ' || limite from orcamentos o join categorias c "
                + "on c.id = o.categoria_id where o.usuario_id = ? and c.nome = 'Lazer' order by mes", String.class, usuario.id()))
                .containsExactly("2026-08 500.00", "2026-11 400.00", "2027-11 1.00");
    }

    @Test
    void aOrigemSoComCategoriasArquivadasNaoTemCopia() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarOExemplo(usuario);
        jdbc.update("insert into orcamentos (usuario_id, mes, categoria_id, limite) values (?, '2026-10-01', ?, 2600.00)", usuario.id(),
                idDaCategoria(usuario, "Moradia"));
        assertThat(salvar(usuario, "2026-11", "Lazer=400.00")).hasStatus(204);
        assertThat(api.acao(usuario, "/api/categorias/{id}/arquivar", idDaCategoria(usuario, "Lazer"))).hasStatus(200);

        assertThat(orcamento(usuario, "2026-12").get("copia").isNull()).isTrue();
        assertThat(api.acao(usuario, "/api/orcamento/copia?mes=2026-12")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("O orçamento de novembro de 2026 só tem categorias arquivadas.");
        assertThat(contar("orcamentos", usuario)).isEqualTo(2);
    }

    @Test
    void oMesPassadoMostraOPrevistoDaAtrasada() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarOExemplo(usuario);
        jdbc.update("update recorrencias set comeca_em = '2026-10-01', ocorrencias_desde = '2026-10-01' where id = ?", exemplo.agua());
        jdbc.update("insert into orcamentos (usuario_id, mes, categoria_id, limite) values (?, '2026-10-01', ?, 2600.00)", usuario.id(),
                idDaCategoria(usuario, "Moradia"));

        JsonNode outubro = orcamento(usuario, "2026-10");

        assertThat(List.of(outubro.get("mes").asString(), outubro.get("editavel").asString())).containsExactly("2026-10", "false");
        assertThat(resumo(outubro.get("resumo"))).isEqualTo("1 2600.00 0.00 96.40 0.0 DENTRO 2600.00 0.00 - 0 0");
        assertThat(linhas(outubro.get("categorias"))).containsExactly("Moradia 2600.00 0.00 96.40 0.0 DENTRO 2600.00 0.00 -");
        assertThat(linhas(outubro.get("categorias").get(0).get("subcategorias")))
                .containsExactly("Contas da casa - 0.00 96.40 - - - - -");
    }

    @Test
    void salvarGravaOMesInteiro() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarOExemplo(usuario);
        assertThat(salvar(usuario, "2026-12", "Moradia=2600.00; Delivery=200.00; Lazer=400.00")).hasStatus(204);
        long moradia = jdbc.queryForObject("select o.id from orcamentos o where o.usuario_id = ? and o.categoria_id = ?", Long.class,
                usuario.id(), idDaCategoria(usuario, "Moradia"));
        assertThat(api.acao(usuario, "/api/categorias/{id}/arquivar", idDaCategoria(usuario, "Lazer"))).hasStatus(200);

        assertThat(salvar(usuario, "2026-12", "Moradia=2700.50; Saúde=600")).hasStatus(204);

        assertThat(limitesNoBanco(usuario)).containsExactly("Lazer 400.00", "Moradia 2700.50", "Saúde 600.00");
        assertThat(jdbc.queryForObject("select o.id from orcamentos o where o.usuario_id = ? and o.categoria_id = ?", Long.class,
                usuario.id(), idDaCategoria(usuario, "Moradia"))).isEqualTo(moradia);
        assertThat(salvar(usuario, "2026-12", "")).hasStatus(204);
        assertThat(limitesNoBanco(usuario)).containsExactly("Lazer 400.00");

        assertThat(api.put(usuario, "/api/orcamento/limites?mes=2026-12", "{\"limites\":[{\"categoriaId\":"
                + idDaCategoria(usuario, "Salário") + ",\"limite\":10}]}")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Escolha uma categoria de despesa.");
        assertThat(api.put(usuario, "/api/orcamento/limites?mes=2026-12", "{\"limites\":[{\"categoriaId\":999999999,\"limite\":10}]}"))
                .hasStatus(422).bodyJson().extractingPath("detail").isEqualTo("Categoria não encontrada.");
        assertThat(salvar(usuario, "2026-12", "Lazer=10.00")).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Escolha uma categoria ativa.");
        com.flux.suporte.ApiDeTeste.assertCampo(salvar(usuario, "2026-12", "Moradia=0"), "limites[0].limite",
                "O limite precisa ser maior que zero.");
        com.flux.suporte.ApiDeTeste.assertCampo(salvar(usuario, "2026-12", "Moradia=10.001"), "limites[0].limite",
                "Use até 2 casas decimais e até 13 dígitos antes da vírgula.");
        com.flux.suporte.ApiDeTeste.assertCampo(salvar(usuario, "2026-12", "Moradia=10; Moradia=20"), "limites",
                "Cada categoria entra uma vez só.");
        com.flux.suporte.ApiDeTeste.assertCampo(api.put(usuario, "/api/orcamento/limites?mes=2026-12",
                "{\"limites\":[{\"categoriaId\":null,\"limite\":10}]}"), "limites[0].categoriaId", "Escolha a categoria.");
        com.flux.suporte.ApiDeTeste.assertCampo(api.put(usuario, "/api/orcamento/limites?mes=2026-12", "{}"), "limites",
                "Informe os limites.");
        assertThat(limitesNoBanco(usuario)).containsExactly("Lazer 400.00");
    }

    @Test
    void osLimitesDoDialogoComOGastoDoMesAnterior() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarNovembro(usuario);
        assertThat(salvar(usuario, "2026-12", "Moradia=2600.00; Delivery=200.00")).hasStatus(204);

        JsonNode limites = exato(api.get(usuario, "/api/orcamento/limites?mes=2026-12"));

        assertThat(List.of(limites.get("mes").asString(), limites.get("mesAnterior").asString())).containsExactly("2026-12", "2026-11");
        long alimentacao = idDaCategoria(usuario, "Alimentação");
        long moradia = idDaCategoria(usuario, "Moradia");
        long transporte = idDaCategoria(usuario, "Transporte");
        assertThat(limites.get("categorias").valueStream().map(item -> item.get("nome").asString() + " "
                + texto(item.get("principalId")) + " " + texto(item.get("limite")) + " " + texto(item.get("gastoDoMesAnterior"))).toList())
                .containsExactly(
                        "Alimentação - - 1642.35",
                        "Delivery " + alimentacao + " 200.00 250.00",
                        "Mercado " + alimentacao + " - 930.20",
                        "Restaurante " + alimentacao + " - 412.15",
                        "Assinaturas - - 289.70",
                        "Compras - - 689.90",
                        "Educação - - 350.00",
                        "Lazer - - 214.00",
                        "Moradia - 2600.00 2480.00",
                        "Aluguel " + moradia + " - 1850.00",
                        "Condomínio " + moradia + " - 420.00",
                        "Contas da casa " + moradia + " - 210.00",
                        "Outras despesas - - 0.00",
                        "Saúde - - 540.00",
                        "Transporte - - 712.40",
                        "App de transporte " + transporte + " - 0.00",
                        "Combustível " + transporte + " - 0.00",
                        "Transporte público " + transporte + " - 0.00");
    }

    @Test
    void oLimiteEhUsoDaCategoria() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        montarOExemplo(usuario);
        long viagens = api.idCriado(api.post(usuario, "/api/categorias", categoria("Viagens Fictícias", "DESPESA", null)));
        assertThat(salvar(usuario, "2026-11", "Viagens Fictícias=900.00")).hasStatus(204);
        assertThat(salvar(usuario, "2026-12", "Viagens Fictícias=900.00")).hasStatus(204);

        assertThat(api.delete(usuario, "/api/categorias/{id}", viagens)).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Esta categoria não pode ser excluída porque tem 2 limites de orçamento. "
                        + "Arquive a categoria para tirá-la dos seletores.");
        assertThat(salvar(usuario, "2026-12", "")).hasStatus(204);
        assertThat(api.delete(usuario, "/api/categorias/{id}", viagens)).hasStatus(422).bodyJson().extractingPath("detail")
                .isEqualTo("Esta categoria não pode ser excluída porque tem 1 limite de orçamento. "
                        + "Arquive a categoria para tirá-la dos seletores.");
    }

    private String mesMostrado(UsuarioDeTeste usuario, String mes) {
        return orcamento(usuario, mes).get("mes").asString();
    }

    private List<String> limitesNoBanco(UsuarioDeTeste usuario) {
        return jdbc.queryForList("select c.nome || ' ' || o.limite from orcamentos o join categorias c on c.id = o.categoria_id "
                + "where o.usuario_id = ? and o.mes = '2026-12-01' order by c.nome", String.class, usuario.id());
    }
}
