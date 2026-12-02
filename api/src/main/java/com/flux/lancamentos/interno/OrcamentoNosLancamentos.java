package com.flux.lancamentos.interno;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.flux.cartoes.CartaoResumo;
import com.flux.cartoes.CartoesConsulta;
import com.flux.contas.ContaResumo;
import com.flux.contas.ContasConsulta;
import com.flux.lancamentos.LancamentosDoOrcamento;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrcamentoNosLancamentos implements LancamentosDoOrcamento {

    private final LancamentoRepository lancamentos;
    private final FaturaRepository faturas;
    private final ContasConsulta contas;
    private final CartoesConsulta cartoes;

    public OrcamentoNosLancamentos(LancamentoRepository lancamentos, FaturaRepository faturas, ContasConsulta contas,
                                   CartoesConsulta cartoes) {
        this.lancamentos = lancamentos;
        this.faturas = faturas;
        this.contas = contas;
        this.cartoes = cartoes;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DespesaDaCategoria> despesas(Long usuarioId, YearMonth mes) {
        return lancamentos.despesasPorCategoria(usuarioId, TipoLancamento.DESPESA, mes.atDay(1), mes.atEndOfMonth()).stream()
                .map(gasto -> new DespesaDaCategoria(gasto.categoriaId(), gasto.soma().negate().setScale(2, RoundingMode.UNNECESSARY)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LocalDate primeiraData(Long usuarioId) {
        return Stream.concat(contas.listar(usuarioId).stream().map(ContaResumo::dataSaldoInicial),
                lancamentos.primeiraDataDoUsuario(usuarioId).stream()).min(Comparator.naturalOrder()).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public LocalDate inicioDasFaturas(Long usuarioId, YearMonth mes) {
        LocalDate inicio = mes.atDay(1);
        for (FaturasDoCartao doCartao : faturasDosCartoes(usuarioId).values()) {
            LocalDate daFatura = doCartao.inicio(mes);
            if (daFatura.isBefore(inicio)) {
                inicio = daFatura;
            }
        }
        return inicio;
    }

    @Override
    @Transactional(readOnly = true)
    public List<YearMonth> mesesDasFaturas(Long usuarioId, List<CompraNoCartao> compras) {
        if (compras.isEmpty()) {
            return List.of();
        }
        Map<Long, FaturasDoCartao> porCartao = faturasDosCartoes(usuarioId);
        return compras.stream().map(compra -> {
            FaturasDoCartao doCartao = porCartao.get(compra.cartaoId());
            return doCartao == null ? null : doCartao.faturaDe(compra.data());
        }).toList();
    }

    /** Os cartões do usuário com as faturas gravadas: duas consultas, quantos forem os cartões. */
    private Map<Long, FaturasDoCartao> faturasDosCartoes(Long usuarioId) {
        Map<Long, List<Fatura>> gravadas = faturas.findAllByUsuarioId(usuarioId).stream()
                .collect(Collectors.groupingBy(Fatura::getCartaoId));
        Map<Long, FaturasDoCartao> porCartao = new HashMap<>();
        for (CartaoResumo cartao : cartoes.listar(usuarioId)) {
            porCartao.put(cartao.id(), new FaturasDoCartao(usuarioId, cartao, gravadas.getOrDefault(cartao.id(), List.of())));
        }
        return porCartao;
    }
}
