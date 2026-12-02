package com.flux.orcamento.interno;

import java.util.ArrayList;
import java.util.List;

import com.flux.suporte.UsuariosDeTeste.UsuarioDeTeste;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.flux.suporte.ApiDeTeste.categoria;
import static org.assertj.core.api.Assertions.assertThat;

class DesempenhoDoOrcamentoIT extends OrcamentoBase {

    private static final List<String> URIS = List.of("/api/orcamento?mes=2026-12", "/api/orcamento?mes=2026-11",
            "/api/orcamento?mes=2027-01", "/api/orcamento/limites?mes=2026-12");

    @Autowired
    private EntityManagerFactory fabrica;

    @Test
    void oNumeroDeConsultasNaoCresceComAsRecorrenciasOsCartoesEAsCategorias() {
        fixarHojeEm20261125();
        UsuarioDeTeste usuario = usuariosDeTeste.criar();
        Exemplo exemplo = montarNovembro(usuario);
        assertThat(api.acao(usuario, "/api/orcamento/copia?mes=2026-12")).hasStatusOk();
        Statistics estatisticas = fabrica.unwrap(SessionFactory.class).getStatistics();
        estatisticas.setStatisticsEnabled(true);
        try {
            assertThat(contar(estatisticas, usuario)).containsExactly(16L, 16L, 8L, 3L);
            segundaCarga(usuario, exemplo);
            assertThat(contar(estatisticas, usuario)).containsExactly(16L, 16L, 8L, 3L);
        } finally {
            estatisticas.setStatisticsEnabled(false);
        }
    }

    private List<Long> contar(Statistics estatisticas, UsuarioDeTeste usuario) {
        return URIS.stream().map(uri -> {
            estatisticas.clear();
            assertThat(api.get(usuario, uri)).hasStatus(200);
            return estatisticas.getPrepareStatementCount();
        }).toList();
    }

    private void segundaCarga(UsuarioDeTeste usuario, Exemplo exemplo) {
        long moradia = idDaCategoria(usuario, "Moradia");
        assertThat(jdbc.update("insert into recorrencias (usuario_id, descricao, valor, tipo, categoria_id, conta_id, frequencia, "
                + "comeca_em, ocorrencias_desde) select ?, 'Semanal ' || g, 10.00 + g, 'DESPESA', ?, ?, 'SEMANAL', "
                + "date '2026-11-23' + (g % 7), date '2026-11-25' from generate_series(1, 185) g", usuario.id(), moradia,
                exemplo.bancoHorizonte())).isEqualTo(185);
        List<String> limites = new ArrayList<>();
        for (int indice = 1; indice <= 3; indice++) {
            long cartao = novoCartao(usuario, "Cartão extra " + indice, 25, 5, exemplo.bancoHorizonte());
            novaCompra(usuario, cartao, "2026-11-20", "Compra extra " + indice, "100.00", 3);
        }
        for (int indice = 1; indice <= 20; indice++) {
            api.idCriado(api.post(usuario, "/api/categorias", categoria("Extra " + indice, "DESPESA", moradia)));
            limites.add("Extra " + indice + "=10.00");
        }
        assertThat(salvar(usuario, "2026-12", LIMITES_DE_NOVEMBRO + "; " + String.join("; ", limites))).hasStatus(204);
    }
}
