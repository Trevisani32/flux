package com.flux.orcamento.interno;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.flux.categorias.CategoriaResumo;
import com.flux.categorias.CategoriasConsulta;
import com.flux.compartilhado.erro.CampoInvalidoException;
import com.flux.compartilhado.erro.RegraDeNegocioException;
import com.flux.compartilhado.texto.TextoComparavel;
import com.flux.lancamentos.LancamentosDoOrcamento;
import com.flux.lancamentos.LancamentosDoOrcamento.CompraNoCartao;
import com.flux.lancamentos.LancamentosDoOrcamento.DespesaDaCategoria;
import com.flux.orcamento.interno.dto.CopiaResponse;
import com.flux.orcamento.interno.dto.LimitesResponse;
import com.flux.orcamento.interno.dto.OrcamentoResponse;
import com.flux.orcamento.interno.dto.SalvarLimitesRequest;
import com.flux.recorrencias.OcorrenciaPrevista;
import com.flux.recorrencias.RecorrenciasConsulta;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrcamentoService {

    static final int MESES_A_FRENTE = 12;
    private static final DateTimeFormatter MES_E_ANO = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"));
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final OrcamentoRepository repositorio;
    private final CategoriasConsulta categorias;
    private final LancamentosDoOrcamento lancamentos;
    private final RecorrenciasConsulta recorrencias;
    private final Clock clock;

    public OrcamentoService(OrcamentoRepository repositorio, CategoriasConsulta categorias, LancamentosDoOrcamento lancamentos,
                            RecorrenciasConsulta recorrencias, Clock clock) {
        this.repositorio = repositorio;
        this.categorias = categorias;
        this.lancamentos = lancamentos;
        this.recorrencias = recorrencias;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrcamentoResponse doMes(Long usuarioId, YearMonth pedido) {
        YearMonth atual = YearMonth.from(LocalDate.now(clock));
        YearMonth ultimo = atual.plusMonths(MESES_A_FRENTE);
        YearMonth primeiro = primeiroMes(usuarioId, atual);
        YearMonth mes = pedido == null || pedido.isBefore(primeiro) || pedido.isAfter(ultimo) ? atual : pedido;
        List<CategoriaResumo> todas = categorias.listar(usuarioId);
        Map<Long, BigDecimal> limites = limitesDoMes(usuarioId, mes);
        Map<Long, BigDecimal> previstos = limites.isEmpty() ? Map.of() : previstos(usuarioId, mes);
        CalculoDoOrcamento.Montagem montagem = CalculoDoOrcamento.montar(todas, limites, lancamentos.despesas(usuarioId, mes),
                previstos);
        boolean editavel = !mes.isBefore(atual);
        OrcamentoResponse.Copia copia = limites.isEmpty() && editavel ? copia(usuarioId, mes, todas) : null;
        return new OrcamentoResponse(mes.toString(), atual.toString(), primeiro.toString(), ultimo.toString(), editavel,
                montagem.resumo(), montagem.linhas(), montagem.fora(), montagem.despesas(), copia);
    }

    @Transactional(readOnly = true)
    public LimitesResponse limites(Long usuarioId, YearMonth mes) {
        exigirEditavel(mes);
        List<CategoriaResumo> todas = categorias.listar(usuarioId).stream().filter(categoria -> "DESPESA".equals(categoria.natureza()))
                .toList();
        Map<Long, BigDecimal> limites = limitesDoMes(usuarioId, mes);
        YearMonth anterior = mes.minusMonths(1);
        Map<Long, BigDecimal> gastos = new HashMap<>();
        for (DespesaDaCategoria despesa : lancamentos.despesas(usuarioId, anterior)) {
            if (despesa.categoriaId() != null) {
                gastos.put(despesa.categoriaId(), despesa.valor());
            }
        }
        Comparator<CategoriaResumo> ordem = Comparator.comparing(CategoriaResumo::nome, TextoComparavel.ordemAlfabetica())
                .thenComparing(CategoriaResumo::id);
        List<LimitesResponse.Categoria> itens = new ArrayList<>();
        for (CategoriaResumo principal : todas.stream().filter(c -> c.categoriaMaeId() == null && !c.arquivada()).sorted(ordem).toList()) {
            List<CategoriaResumo> filhas = todas.stream().filter(c -> principal.id().equals(c.categoriaMaeId())).toList();
            BigDecimal daPrincipal = gastos.getOrDefault(principal.id(), ZERO);
            for (CategoriaResumo filha : filhas) {
                daPrincipal = daPrincipal.add(gastos.getOrDefault(filha.id(), ZERO));
            }
            itens.add(new LimitesResponse.Categoria(principal.id(), principal.nome(), null, limites.get(principal.id()), daPrincipal));
            for (CategoriaResumo filha : filhas.stream().filter(c -> !c.arquivada()).sorted(ordem).toList()) {
                itens.add(new LimitesResponse.Categoria(filha.id(), filha.nome(), principal.id(), limites.get(filha.id()),
                        gastos.getOrDefault(filha.id(), ZERO)));
            }
        }
        return new LimitesResponse(mes.toString(), anterior.toString(), List.copyOf(itens));
    }

    @Transactional
    public void salvar(Long usuarioId, YearMonth mes, SalvarLimitesRequest pedido) {
        exigirEditavel(mes);
        categorias.travar(usuarioId);
        Map<Long, CategoriaResumo> porId = categorias.listar(usuarioId).stream()
                .collect(Collectors.toMap(CategoriaResumo::id, Function.identity()));
        Map<Long, BigDecimal> novos = new LinkedHashMap<>();
        for (SalvarLimitesRequest.Limite item : pedido.limites()) {
            CategoriaResumo categoria = porId.get(item.categoriaId());
            if (categoria == null) {
                throw new RegraDeNegocioException("Categoria não encontrada.");
            }
            if (!"DESPESA".equals(categoria.natureza())) {
                throw new RegraDeNegocioException("Escolha uma categoria de despesa.");
            }
            if (categoria.arquivada()) {
                throw new RegraDeNegocioException("Escolha uma categoria ativa.");
            }
            if (novos.put(categoria.id(), item.limite()) != null) {
                throw new CampoInvalidoException("limites", "Cada categoria entra uma vez só.");
            }
        }
        Instant agora = agora();
        LocalDate dia = mes.atDay(1);
        for (Orcamento existente : repositorio.findAllByUsuarioIdAndMes(usuarioId, dia)) {
            BigDecimal novo = novos.remove(existente.getCategoriaId());
            if (novo != null) {
                existente.alterar(novo, agora);
            } else if (!porId.get(existente.getCategoriaId()).arquivada()) {
                repositorio.delete(existente);
            }
        }
        novos.forEach((categoriaId, limite) -> repositorio.save(new Orcamento(usuarioId, dia, categoriaId, limite, agora)));
    }

    @Transactional
    public CopiaResponse copiar(Long usuarioId, YearMonth mes) {
        exigirEditavel(mes);
        categorias.travar(usuarioId);
        LocalDate dia = mes.atDay(1);
        if (repositorio.existsByUsuarioIdAndMes(usuarioId, dia)) {
            throw new RegraDeNegocioException("Este mês já tem orçamento. Edite os limites.");
        }
        List<CategoriaResumo> todas = categorias.listar(usuarioId);
        YearMonth origem = repositorio.ultimoMesAntes(usuarioId, dia).map(YearMonth::from)
                .orElseThrow(() -> new RegraDeNegocioException("Não há orçamento antes deste mês para copiar."));
        Map<Long, BigDecimal> daOrigem = limitesDoMes(usuarioId, origem);
        Map<Long, BigDecimal> ativos = ativos(daOrigem, todas);
        if (ativos.isEmpty()) {
            throw new RegraDeNegocioException("O orçamento de " + origem.atDay(1).format(MES_E_ANO) + " só tem categorias arquivadas.");
        }
        Instant agora = agora();
        ativos.forEach((categoriaId, limite) -> repositorio.save(new Orcamento(usuarioId, dia, categoriaId, limite, agora)));
        return new CopiaResponse(origem.toString(), ativos.size(), daOrigem.size() - ativos.size());
    }

    /** Decisão 40: o mês atual e os 12 seguintes mudam; os outros, não. */
    private void exigirEditavel(YearMonth mes) {
        YearMonth atual = YearMonth.from(LocalDate.now(clock));
        if (mes.isBefore(atual)) {
            throw new RegraDeNegocioException("Os meses que já passaram não mudam.");
        }
        YearMonth ultimo = atual.plusMonths(MESES_A_FRENTE);
        if (mes.isAfter(ultimo)) {
            throw new RegraDeNegocioException("O orçamento vai até " + ultimo.atDay(1).format(MES_E_ANO) + ".");
        }
    }

    /** Decisão 40: o primeiro mês com orçamento ou com dados (o primeiro dado de Relatórios), nunca depois do atual. */
    private YearMonth primeiroMes(Long usuarioId, YearMonth atual) {
        YearMonth primeiro = atual;
        LocalDate dado = lancamentos.primeiraData(usuarioId);
        if (dado != null && YearMonth.from(dado).isBefore(primeiro)) {
            primeiro = YearMonth.from(dado);
        }
        Optional<LocalDate> comOrcamento = repositorio.primeiroMes(usuarioId);
        if (comOrcamento.isPresent() && YearMonth.from(comOrcamento.get()).isBefore(primeiro)) {
            primeiro = YearMonth.from(comOrcamento.get());
        }
        return primeiro;
    }

    private Map<Long, BigDecimal> limitesDoMes(Long usuarioId, YearMonth mes) {
        Map<Long, BigDecimal> limites = new HashMap<>();
        repositorio.findAllByUsuarioIdAndMes(usuarioId, mes.atDay(1))
                .forEach(orcamento -> limites.put(orcamento.getCategoriaId(), orcamento.getLimite().setScale(2)));
        return limites;
    }

    /**
     * Decisões 21 e 42: o previsto de despesa do mês por categoria, o mesmo da faixa de Lançamentos: na conta, a ocorrência
     * com a data no mês; no cartão, a que cai na fatura que vence no mês.
     */
    private Map<Long, BigDecimal> previstos(Long usuarioId, YearMonth mes) {
        List<OcorrenciaPrevista> despesas = recorrencias.previstas(usuarioId, lancamentos.inicioDasFaturas(usuarioId, mes),
                mes.atEndOfMonth()).stream().filter(ocorrencia -> "DESPESA".equals(ocorrencia.tipo()) && ocorrencia.categoriaId() != null)
                .toList();
        List<OcorrenciaPrevista> noCartao = despesas.stream().filter(ocorrencia -> ocorrencia.cartaoId() != null).toList();
        List<YearMonth> faturas = lancamentos.mesesDasFaturas(usuarioId, noCartao.stream()
                .map(ocorrencia -> new CompraNoCartao(ocorrencia.cartaoId(), ocorrencia.data())).toList());
        Map<Long, BigDecimal> previstos = new HashMap<>();
        for (OcorrenciaPrevista ocorrencia : despesas) {
            if (ocorrencia.contaId() != null && YearMonth.from(ocorrencia.data()).equals(mes)) {
                previstos.merge(ocorrencia.categoriaId(), ocorrencia.valorPrevisto(), BigDecimal::add);
            }
        }
        for (int i = 0; i < noCartao.size(); i++) {
            if (mes.equals(faturas.get(i))) {
                previstos.merge(noCartao.get(i).categoriaId(), noCartao.get(i).valorPrevisto(), BigDecimal::add);
            }
        }
        return previstos;
    }

    private OrcamentoResponse.Copia copia(Long usuarioId, YearMonth mes, List<CategoriaResumo> todas) {
        Optional<LocalDate> origem = repositorio.ultimoMesAntes(usuarioId, mes.atDay(1));
        if (origem.isEmpty()) {
            return null;
        }
        Map<Long, BigDecimal> daOrigem = limitesDoMes(usuarioId, YearMonth.from(origem.get()));
        Map<Long, BigDecimal> ativos = ativos(daOrigem, todas);
        if (ativos.isEmpty()) {
            return null;
        }
        return new OrcamentoResponse.Copia(YearMonth.from(origem.get()).toString(), ativos.size(),
                CalculoDoOrcamento.orcado(todas, ativos), daOrigem.size() - ativos.size());
    }

    /** Decisão 41: só os limites das categorias ativas passam para o mês novo. */
    private static Map<Long, BigDecimal> ativos(Map<Long, BigDecimal> limites, List<CategoriaResumo> todas) {
        Map<Long, CategoriaResumo> porId = todas.stream().collect(Collectors.toMap(CategoriaResumo::id, Function.identity()));
        Map<Long, BigDecimal> ativos = new HashMap<>();
        limites.forEach((categoriaId, limite) -> {
            if (!porId.get(categoriaId).arquivada()) {
                ativos.put(categoriaId, limite);
            }
        });
        return ativos;
    }

    private Instant agora() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
