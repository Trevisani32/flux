package com.flux.recorrencias.interno;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.flux.recorrencias.RecorrenciasNaImportacao.Candidatas;
import com.flux.recorrencias.RecorrenciasNaImportacao.Movimento;
import com.flux.recorrencias.interno.dto.OcorrenciaResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EscolhaDasLigacoesTest {

    private static OcorrenciaResponse o(long recorrencia, String periodo, String data, String descricao, String valor, boolean varia) {
        return ocorrencia(recorrencia, periodo, data, descricao, valor, varia, "DESPESA", 1L, null);
    }

    private static OcorrenciaResponse ocorrencia(long recorrencia, String periodo, String data, String descricao, String valor,
                                                 boolean varia, String tipo, Long conta, Long cartao) {
        BigDecimal previsto = new BigDecimal(valor);
        return new OcorrenciaResponse(recorrencia, LocalDate.parse(periodo), LocalDate.parse(data), null, descricao, tipo,
                "DESPESA".equals(tipo) ? previsto.negate() : previsto, previsto, varia, conta, null, cartao, null, null, 4L, null, null,
                false, null);
    }

    private static Movimento m(int linha, String data, String valor, boolean sugerir) {
        return new Movimento(linha, LocalDate.parse(data), new BigDecimal(valor), sugerir);
    }

    private static List<String> resumo(List<Candidatas> todas) {
        return todas.stream().map(c -> c.linha() + " " + c.candidatas().stream().map(x -> x.descricao()).toList().toString()
                .replace(" ", "").replace(",", ", ") + " " + (c.sugerida() == null ? "-" : c.sugerida().descricao())).toList();
    }

    @Test
    void oExemploDaRevisao() {
        List<OcorrenciaResponse> ocorrencias = List.of(o(1, "2026-11-01", "2026-11-26", "Internet", "119.90", false),
                o(16, "2026-11-01", "2026-11-24", "Plano", "115.00", false), o(2, "2026-11-23", "2026-11-27", "Diarista", "180.00", false),
                o(12, "2026-11-01", "2026-11-20", "Agua", "96.40", true), o(3, "2026-11-01", "2026-11-28", "Academia", "99.90", false));
        List<Movimento> movimentos = List.of(m(1, "2026-11-25", "-119.90", true), m(2, "2026-11-24", "-180.00", true),
                m(3, "2026-11-23", "-102.15", true), m(4, "2026-11-22", "-210.00", true), m(5, "2026-11-21", "-34.90", true),
                m(6, "2026-11-03", "-1850.00", false), m(7, "2026-11-26", "-99.90", false));
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, movimentos, ocorrencias))).containsExactly("1 [Internet, Plano] Internet",
                "2 [Diarista] Diarista", "3 [Agua] Agua", "4 [] -", "5 [] -", "6 [] -", "7 [Academia] -");
    }

    @Test
    void naQueVariaOsDiasVencemOValor() {
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(3, "2026-11-23", "-102.15", true),
                m(5, "2026-11-21", "-54.90", true)), List.of(o(12, "2026-11-01", "2026-11-20", "Agua", "96.40", true)))))
                .containsExactly("3 [Agua] -", "5 [Agua] Agua");
    }

    @Test
    void umAUmPelaMelhorDiferenca() {
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-25", "-119.90", true),
                m(8, "2026-11-24", "-119.90", true)), List.of(o(1, "2026-11-01", "2026-11-26", "Internet", "119.90", false),
                o(16, "2026-11-01", "2026-11-24", "Plano", "115.00", false)))))
                .containsExactly("1 [Internet, Plano] Internet", "8 [Plano, Internet] Plano");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-25", "-119.90", true),
                m(8, "2026-11-26", "-119.90", true)), List.of(o(1, "2026-11-01", "2026-11-26", "Internet", "119.90", false),
                o(16, "2026-11-01", "2026-11-24", "Plano", "115.00", false)))))
                .containsExactly("1 [Internet, Plano] Plano", "8 [Internet, Plano] Internet");
    }

    @Test
    void oCustoCresceComAsLinhasENaoComLinhasVezesOcorrencias() {
        List<OcorrenciaResponse> ocorrencias = new java.util.ArrayList<>();
        for (int semana = 0; semana < 200; semana++) {
            for (int dia = 0; dia < 63; dia += 7) {
                String data = LocalDate.parse("2026-09-23").plusDays(dia + semana % 7).toString();
                ocorrencias.add(o(semana + 1, data, data, "Semanal " + semana, "10" + semana % 10 + ".00", false));
            }
        }
        List<Movimento> movimentos = new java.util.ArrayList<>();
        for (int linha = 1; linha <= 3000; linha++) {
            movimentos.add(m(linha, LocalDate.parse("2026-09-23").plusDays(linha % 63).toString(), "-" + (100 + linha % 10) + ".00", true));
        }
        long inicio = System.nanoTime();
        List<Candidatas> todas = EscolhaDasLigacoes.escolher(1L, null, movimentos, ocorrencias);
        long milissegundos = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(List.of(ocorrencias.size(), todas.size(), todas.stream().mapToInt(c -> c.candidatas().size()).sum(),
                (int) todas.stream().filter(c -> c.sugerida() != null).count())).containsExactly(1800, 3000, 583842, 1800);
        assertThat(milissegundos).isLessThan(10_000);
    }

    @Test
    void asFronteirasDosDiasEDoValor() {
        List<OcorrenciaResponse> fixa = List.of(o(1, "2026-11-01", "2026-11-10", "Fixa", "100.00", false));
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-07", "-110.00", true),
                m(2, "2026-11-13", "-90.00", true), m(3, "2026-11-06", "-100.00", true), m(4, "2026-11-14", "-100.00", true),
                m(5, "2026-11-10", "-110.01", true), m(6, "2026-11-10", "-89.99", true), m(7, "2026-11-10", "100.00", true)), fixa)))
                .containsExactly("1 [Fixa] Fixa", "2 [Fixa] -", "3 [] -", "4 [] -", "5 [] -", "6 [] -", "7 [] -");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-10", "-150.00", true),
                m(2, "2026-11-10", "-150.01", true), m(3, "2026-11-10", "-50.00", true), m(4, "2026-11-10", "-49.99", true)),
                List.of(o(2, "2026-11-01", "2026-11-10", "Varia", "100.00", true)))))
                .containsExactly("1 [Varia] Varia", "2 [] -", "3 [Varia] -", "4 [] -");
        assertThat(resumo(EscolhaDasLigacoes.escolher(null, 1L, List.of(m(1, "2026-11-10", "-100.00", true)), fixa)))
                .containsExactly("1 [] -");
    }

    @Test
    void oLugarEOTipo() {
        List<OcorrenciaResponse> fixa = List.of(o(1, "2026-11-01", "2026-11-10", "Fixa", "100.00", false));
        assertThat(resumo(EscolhaDasLigacoes.escolher(2L, null, List.of(m(1, "2026-11-10", "-100.00", true)), fixa)))
                .containsExactly("1 [] -");
        List<OcorrenciaResponse> salario = List.of(ocorrencia(5, "2026-12-01", "2026-12-05", "Salario", "8200.00", false, "RECEITA", 1L,
                null));
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-12-05", "8200.00", true),
                m(2, "2026-12-05", "-8200.00", true)), salario))).containsExactly("1 [Salario] Salario", "2 [] -");
        OcorrenciaResponse netflix = ocorrencia(9, "2026-11-01", "2026-11-28", "Netflix", "55.90", false, "DESPESA", null, 2L);
        assertThat(resumo(EscolhaDasLigacoes.escolher(null, 2L, List.of(m(1, "2026-11-28", "-55.90", true)),
                List.of(netflix, fixa.getFirst())))).containsExactly("1 [Netflix] Netflix");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-28", "-55.90", true)), List.of(netflix))))
                .containsExactly("1 [] -");
    }

    @Test
    void oEmpateFicaComALinhaMaisAntigaDepoisONumeroDepoisAOcorrencia() {
        List<OcorrenciaResponse> internet = List.of(o(1, "2026-11-01", "2026-11-26", "Internet", "119.90", false));
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(4, "2026-11-28", "-119.90", true),
                m(9, "2026-11-24", "-119.90", true)), internet))).containsExactly("4 [Internet] -", "9 [Internet] Internet");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(4, "2026-11-25", "-119.90", true),
                m(2, "2026-11-25", "-119.90", true)), internet))).containsExactly("4 [Internet] -", "2 [Internet] Internet");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-25", "-100.00", true)),
                List.of(o(5, "2026-11-01", "2026-11-24", "A", "100.00", false), o(3, "2026-11-01", "2026-11-26", "B", "100.00", false)))))
                .containsExactly("1 [A, B] A");
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(1, "2026-11-25", "-100.00", true)),
                List.of(o(9, "2026-11-01", "2026-11-26", "C", "100.00", false), o(4, "2026-11-01", "2026-11-26", "D", "100.00", false)))))
                .containsExactly("1 [D, C] D");
    }

    @Test
    void aLinhaQueNaoVemMarcadaTemCandidatasMasNaoTomaAOcorrencia() {
        assertThat(resumo(EscolhaDasLigacoes.escolher(1L, null, List.of(m(7, "2026-11-28", "-99.90", false),
                m(1, "2026-11-26", "-99.90", true)), List.of(o(3, "2026-11-01", "2026-11-28", "Academia", "99.90", false)))))
                .containsExactly("7 [Academia] -", "1 [Academia] Academia");
    }
}
