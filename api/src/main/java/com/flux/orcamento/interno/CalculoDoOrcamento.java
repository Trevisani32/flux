package com.flux.orcamento.interno;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.flux.categorias.CategoriaResumo;
import com.flux.compartilhado.texto.TextoComparavel;
import com.flux.lancamentos.LancamentosDoOrcamento.DespesaDaCategoria;
import com.flux.orcamento.interno.dto.OrcamentoResponse.CategoriaFora;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Fora;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Linha;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Nivel;
import com.flux.orcamento.interno.dto.OrcamentoResponse.Resumo;

/**
 * O orçamento de um mês (decisões 39, 43 e 44 da Fatia 07d), sem banco. Os valores chegam sem sinal e com escala 2.
 *
 * <ul>
 *   <li>a principal com limite é uma linha e soma as subcategorias (ativas e arquivadas) e o lançado direto nela; a
 *       subcategoria com limite cuja principal não tem limite é uma linha própria; a com limite dentro de uma principal com
 *       limite fica dentro dela e não entra no total orçado, para não contar duas vezes;</li>
 *   <li>dentro da principal, as subcategorias com limite, gasto ou previsto e, se houver alguma, o "Direto em" quando a
 *       principal tem gasto ou previsto próprio;</li>
 *   <li>o percentual é gasto × 100 ÷ limite, com 1 casa, HALF_UP; o nível (a cor) sai do percentual mostrado; no resumo,
 *       {@code perto} conta as linhas de 80,0% em diante que não passaram do limite (as de 100,0% no limite também) e
 *       {@code acima}, as que passaram;</li>
 *   <li>"Fora do orçamento": "Sem categoria" e, de cada principal sem limite, o gasto dela e das subcategorias sem limite;
 *       o gasto do resumo mais o de fora é a soma das despesas;</li>
 *   <li>a ordem das linhas: o percentual, maior primeiro; o gasto, maior primeiro; o nome (com a principal), em ordem
 *       alfabética do pt-BR; o id. Dentro da principal, primeiro as com limite, pelo percentual; depois o gasto, o previsto,
 *       o nome e o id. Fora: o gasto, maior primeiro, e o nome.</li>
 * </ul>
 */
final class CalculoDoOrcamento {

    static final String SEM_CATEGORIA = "Sem categoria";
    static final String DIRETO_EM = "Direto em ";

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal OITENTA = new BigDecimal("80.0");
    private static final Comparator<String> ALFABETICA = TextoComparavel.ordemAlfabetica();

    private static final Comparator<Linha> ORDEM_DAS_LINHAS = Comparator.comparing(Linha::percentual, Comparator.reverseOrder())
            .thenComparing(Linha::gasto, Comparator.reverseOrder())
            .thenComparing(CalculoDoOrcamento::nomeCompleto, ALFABETICA)
            .thenComparing(Linha::id);

    private static final Comparator<Linha> ORDEM_DENTRO = Comparator.comparing((Linha linha) -> linha.limite() == null)
            .thenComparing(linha -> linha.percentual() == null ? BigDecimal.ZERO : linha.percentual(), Comparator.reverseOrder())
            .thenComparing(Linha::gasto, Comparator.reverseOrder())
            .thenComparing(Linha::previsto, Comparator.reverseOrder())
            .thenComparing(Linha::nome, ALFABETICA)
            .thenComparing(Linha::id);

    private static final Comparator<CategoriaFora> ORDEM_DE_FORA = Comparator.comparing(CategoriaFora::valor, Comparator.reverseOrder())
            .thenComparing(CategoriaFora::nome, ALFABETICA)
            .thenComparing(CategoriaFora::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private CalculoDoOrcamento() {
    }

    /** O resumo (nulo sem limite), as linhas, o que fica fora e o total das despesas do mês. */
    record Montagem(Resumo resumo, List<Linha> linhas, Fora fora, BigDecimal despesas) {
    }

    /**
     * {@code categorias}: todas as do usuário (as de receita são ignoradas); {@code limites} e {@code previstos}, pelo id da
     * categoria (o previsto sem categoria não entra).
     */
    static Montagem montar(List<CategoriaResumo> categorias, Map<Long, BigDecimal> limites, List<DespesaDaCategoria> despesas,
                           Map<Long, BigDecimal> previstos) {
        Map<Long, CategoriaResumo> porId = new HashMap<>();
        Map<Long, List<CategoriaResumo>> filhas = new HashMap<>();
        for (CategoriaResumo categoria : categorias) {
            if ("DESPESA".equals(categoria.natureza())) {
                porId.put(categoria.id(), categoria);
                if (categoria.categoriaMaeId() != null) {
                    filhas.computeIfAbsent(categoria.categoriaMaeId(), id -> new ArrayList<>()).add(categoria);
                }
            }
        }
        Map<Long, BigDecimal> gastos = new HashMap<>();
        BigDecimal semCategoria = ZERO;
        BigDecimal total = ZERO;
        for (DespesaDaCategoria despesa : despesas) {
            total = total.add(despesa.valor());
            if (despesa.categoriaId() == null) {
                semCategoria = semCategoria.add(despesa.valor());
            } else {
                Objects.requireNonNull(porId.get(despesa.categoriaId()), "categoria de despesa");
                gastos.merge(despesa.categoriaId(), despesa.valor(), BigDecimal::add);
            }
        }
        List<Linha> linhas = new ArrayList<>();
        List<CategoriaFora> fora = new ArrayList<>();
        for (CategoriaResumo principal : porId.values()) {
            if (principal.categoriaMaeId() != null) {
                continue;
            }
            List<CategoriaResumo> subcategorias = filhas.getOrDefault(principal.id(), List.of());
            BigDecimal limite = limites.get(principal.id());
            if (limite != null) {
                BigDecimal gasto = valor(gastos, principal.id());
                BigDecimal previsto = valor(previstos, principal.id());
                List<Linha> dentro = new ArrayList<>();
                for (CategoriaResumo sub : subcategorias) {
                    gasto = gasto.add(valor(gastos, sub.id()));
                    previsto = previsto.add(valor(previstos, sub.id()));
                    if (limites.containsKey(sub.id()) || valor(gastos, sub.id()).signum() > 0 || valor(previstos, sub.id()).signum() > 0) {
                        dentro.add(linha(sub.id(), sub.nome(), null, sub.arquivada(), false, limites.get(sub.id()),
                                valor(gastos, sub.id()), valor(previstos, sub.id()), List.of()));
                    }
                }
                if (!dentro.isEmpty() && (valor(gastos, principal.id()).signum() > 0 || valor(previstos, principal.id()).signum() > 0)) {
                    dentro.add(linha(principal.id(), DIRETO_EM + principal.nome(), null, false, true, null,
                            valor(gastos, principal.id()), valor(previstos, principal.id()), List.of()));
                }
                dentro.sort(ORDEM_DENTRO);
                linhas.add(linha(principal.id(), principal.nome(), null, principal.arquivada(), false, limite, gasto, previsto,
                        List.copyOf(dentro)));
            } else {
                BigDecimal resto = valor(gastos, principal.id());
                for (CategoriaResumo sub : subcategorias) {
                    BigDecimal limiteDaSub = limites.get(sub.id());
                    if (limiteDaSub == null) {
                        resto = resto.add(valor(gastos, sub.id()));
                    } else {
                        linhas.add(linha(sub.id(), sub.nome(), principal.nome(), sub.arquivada(), false, limiteDaSub,
                                valor(gastos, sub.id()), valor(previstos, sub.id()), List.of()));
                    }
                }
                if (resto.signum() > 0) {
                    fora.add(new CategoriaFora(principal.id(), principal.nome(), principal.arquivada(), resto));
                }
            }
        }
        if (semCategoria.signum() > 0) {
            fora.add(new CategoriaFora(null, SEM_CATEGORIA, false, semCategoria));
        }
        linhas.sort(ORDEM_DAS_LINHAS);
        fora.sort(ORDEM_DE_FORA);
        BigDecimal totalDeFora = fora.stream().map(CategoriaFora::valor).reduce(ZERO, BigDecimal::add);
        return new Montagem(limites.isEmpty() ? null : resumo(linhas, limites.size()), List.copyOf(linhas),
                new Fora(totalDeFora, List.copyOf(fora)), total);
    }

    /** Decisão 39: o total orçado sem contar duas vezes, só das principais com limite e das subcategorias cuja principal não tem. */
    static BigDecimal orcado(List<CategoriaResumo> categorias, Map<Long, BigDecimal> limites) {
        Map<Long, CategoriaResumo> porId = new HashMap<>();
        categorias.forEach(categoria -> porId.put(categoria.id(), categoria));
        BigDecimal orcado = ZERO;
        for (Map.Entry<Long, BigDecimal> limite : limites.entrySet()) {
            Long mae = porId.get(limite.getKey()).categoriaMaeId();
            if (mae == null || !limites.containsKey(mae)) {
                orcado = orcado.add(limite.getValue());
            }
        }
        return orcado;
    }

    /** Decisão 43: gasto × 100 ÷ limite, com 1 casa, HALF_UP (89,05% vira 89,1%). */
    static BigDecimal percentual(BigDecimal gasto, BigDecimal limite) {
        return gasto.multiply(CEM).divide(limite, 1, RoundingMode.HALF_UP);
    }

    /** Decisão 43: o nível do percentual mostrado; 79,95% aparece como 80,0% e já está perto. */
    static Nivel nivel(BigDecimal percentual) {
        if (percentual.compareTo(OITENTA) < 0) {
            return Nivel.DENTRO;
        }
        return percentual.compareTo(CEM) < 0 ? Nivel.PERTO : Nivel.PASSOU;
    }

    private static Resumo resumo(List<Linha> linhas, int limites) {
        BigDecimal orcado = linhas.stream().map(Linha::limite).reduce(ZERO, BigDecimal::add);
        BigDecimal gasto = linhas.stream().map(Linha::gasto).reduce(ZERO, BigDecimal::add);
        BigDecimal previsto = linhas.stream().map(Linha::previsto).reduce(ZERO, BigDecimal::add);
        BigDecimal percentual = percentual(gasto, orcado);
        int perto = (int) linhas.stream().filter(linha -> linha.nivel() != Nivel.DENTRO && linha.passou().signum() == 0).count();
        int acima = (int) linhas.stream().filter(linha -> linha.passou().signum() > 0).count();
        return new Resumo(limites, orcado, gasto, previsto, percentual, nivel(percentual), sobra(gasto, orcado), passou(gasto, orcado),
                passaComPrevisto(gasto, previsto, orcado), perto, acima);
    }

    private static Linha linha(Long id, String nome, String nomeDaPrincipal, boolean arquivada, boolean direto, BigDecimal limite,
                               BigDecimal gasto, BigDecimal previsto, List<Linha> subcategorias) {
        if (limite == null) {
            return new Linha(id, nome, nomeDaPrincipal, arquivada, direto, null, gasto, previsto, null, null, null, null, null,
                    subcategorias);
        }
        BigDecimal percentual = percentual(gasto, limite);
        return new Linha(id, nome, nomeDaPrincipal, arquivada, direto, limite, gasto, previsto, percentual, nivel(percentual),
                sobra(gasto, limite), passou(gasto, limite), passaComPrevisto(gasto, previsto, limite), subcategorias);
    }

    private static BigDecimal sobra(BigDecimal gasto, BigDecimal limite) {
        return gasto.compareTo(limite) <= 0 ? limite.subtract(gasto) : ZERO;
    }

    private static BigDecimal passou(BigDecimal gasto, BigDecimal limite) {
        return gasto.compareTo(limite) > 0 ? gasto.subtract(limite) : ZERO;
    }

    /** Decisão 43: com previsto, o quanto o gasto mais o previsto passa do limite; nulo quando não passa. */
    private static BigDecimal passaComPrevisto(BigDecimal gasto, BigDecimal previsto, BigDecimal limite) {
        BigDecimal comPrevisto = gasto.add(previsto);
        return previsto.signum() > 0 && comPrevisto.compareTo(limite) > 0 ? comPrevisto.subtract(limite) : null;
    }

    private static BigDecimal valor(Map<Long, BigDecimal> valores, Long id) {
        return valores.getOrDefault(id, ZERO);
    }

    private static String nomeCompleto(Linha linha) {
        return linha.nomeDaPrincipal() == null ? linha.nome() : linha.nomeDaPrincipal() + " › " + linha.nome();
    }
}
