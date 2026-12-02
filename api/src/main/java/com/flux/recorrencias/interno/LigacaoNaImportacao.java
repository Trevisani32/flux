package com.flux.recorrencias.interno;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.flux.lancamentos.LancamentosDasRecorrencias;
import com.flux.recorrencias.RecorrenciasNaImportacao;
import com.flux.recorrencias.interno.dto.OcorrenciaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A ligação das linhas da importação às ocorrências (Fatia 07c, ADR 0024). */
@Service
public class LigacaoNaImportacao implements RecorrenciasNaImportacao {

    private final RecorrenciaService servico;
    private final RecorrenciaRepository recorrencias;
    private final OcorrenciaTratadaRepository tratadas;
    private final LancamentosDasRecorrencias lancamentos;

    public LigacaoNaImportacao(RecorrenciaService servico, RecorrenciaRepository recorrencias, OcorrenciaTratadaRepository tratadas,
                               LancamentosDasRecorrencias lancamentos) {
        this.servico = servico;
        this.recorrencias = recorrencias;
        this.tratadas = tratadas;
        this.lancamentos = lancamentos;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Candidatas> candidatas(Long usuarioId, Long contaId, Long cartaoId, List<Movimento> movimentos) {
        if (movimentos.isEmpty()) {
            return List.of();
        }
        return EscolhaDasLigacoes.escolher(contaId, cartaoId, movimentos, visiveis(usuarioId,
                movimentos.stream().map(Movimento::data).toList()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Confirmada> confirmar(Long usuarioId, Long contaId, Long cartaoId, List<Ligacao> ligacoes) {
        if (ligacoes.isEmpty()) {
            return List.of();
        }
        recorrencias.travarRecorrenciasDoUsuario(usuarioId);
        Map<String, OcorrenciaResponse> porChave = visiveis(usuarioId, ligacoes.stream().map(Ligacao::data).toList()).stream()
                .collect(Collectors.toMap(EscolhaDasLigacoes::chave, Function.identity()));
        Set<String> usadas = new HashSet<>();
        List<Confirmada> gravadas = new ArrayList<>();
        for (Ligacao ligacao : ligacoes) {
            OcorrenciaResponse ocorrencia = porChave.get(ligacao.recorrenciaId() + ":" + ligacao.periodo());
            Movimento movimento = new Movimento(ligacao.linha(), ligacao.data(), ligacao.valor(), false);
            boolean umAlvo = (ligacao.lancamentoId() == null) != (ligacao.compraId() == null);
            if (ocorrencia == null || !EscolhaDasLigacoes.serve(contaId, cartaoId, movimento, ocorrencia) || !umAlvo
                    || !usadas.add(EscolhaDasLigacoes.chave(ocorrencia))) {
                continue;
            }
            servico.efetivar(usuarioId, ocorrencia.recorrenciaId(), ocorrencia.periodo(), ocorrencia.data(), ligacao.lancamentoId(),
                    ligacao.compraId());
            gravadas.add(new Confirmada(ligacao.linha(), ocorrencia.recorrenciaId(), ocorrencia.periodo(), ocorrencia.data(),
                    ocorrencia.descricao()));
        }
        return gravadas;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConfirmadaAMao> confirmadasAMao(Long usuarioId, Collection<Long> lancamentoIds) {
        if (lancamentoIds.isEmpty()) {
            return List.of();
        }
        Set<Long> manuais = lancamentos.lancamentos(usuarioId, lancamentoIds).stream()
                .filter(alvo -> "MANUAL".equals(alvo.origem()) && !alvo.ignorado()).map(LancamentosDasRecorrencias.Alvo::id)
                .collect(Collectors.toSet());
        return manuais.isEmpty() ? List.of() : confirmadas(usuarioId, tratadas.findAllByUsuarioIdAndLancamentoIdIn(usuarioId, manuais),
                OcorrenciaTratada::getLancamentoId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConfirmadaAMao> confirmadasAMaoNoCartao(Long usuarioId, Collection<Long> compraIds) {
        if (compraIds.isEmpty()) {
            return List.of();
        }
        Set<Long> manuais = lancamentos.compras(usuarioId, compraIds).stream()
                .filter(alvo -> "MANUAL".equals(alvo.origem()) && "COMPRA".equals(alvo.tipo())).map(LancamentosDasRecorrencias.Alvo::id)
                .collect(Collectors.toSet());
        return manuais.isEmpty() ? List.of() : confirmadas(usuarioId, tratadas.findAllByUsuarioIdAndCompraIdIn(usuarioId, manuais),
                OcorrenciaTratada::getCompraId);
    }

    /** As efetivadas, com a recorrência lida por projeção: a entidade não fica na transação de quem chama (ela ainda vai travar). */
    private List<ConfirmadaAMao> confirmadas(Long usuarioId, List<OcorrenciaTratada> ligadas, Function<OcorrenciaTratada, Long> alvo) {
        List<OcorrenciaTratada> efetivadas = ligadas.stream()
                .filter(tratada -> tratada.getSituacao() == OcorrenciaTratada.Situacao.EFETIVADA).toList();
        if (efetivadas.isEmpty()) {
            return List.of();
        }
        Map<Long, RecorrenciaRepository.ResumoDaRecorrencia> porId = recorrencias.findAllByUsuarioIdAndIdIn(usuarioId, efetivadas.stream()
                .map(OcorrenciaTratada::getRecorrenciaId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(RecorrenciaRepository.ResumoDaRecorrencia::getId, Function.identity()));
        return efetivadas.stream().map(tratada -> {
            RecorrenciaRepository.ResumoDaRecorrencia recorrencia = porId.get(tratada.getRecorrenciaId());
            return new ConfirmadaAMao(alvo.apply(tratada), recorrencia.getId(), recorrencia.getDescricao(),
                    recorrencia.getFrequencia().name(), tratada.getPeriodo(), recorrencia.isValorVaria());
        }).toList();
    }

    /** As visíveis de 3 dias antes da primeira data a 3 dias depois da última (a janela de hoje − 60 dias a hoje + 12 meses vale). */
    private List<OcorrenciaResponse> visiveis(Long usuarioId, List<LocalDate> datas) {
        LocalDate de = datas.stream().min(Comparator.naturalOrder()).orElseThrow().minusDays(DIAS);
        LocalDate ate = datas.stream().max(Comparator.naturalOrder()).orElseThrow().plusDays(DIAS);
        return servico.ocorrenciasVisiveis(usuarioId, de, ate);
    }
}
