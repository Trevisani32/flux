package com.flux.orcamento.interno;

import java.util.Collection;
import java.util.Optional;

import com.flux.categorias.UsoDaCategoria;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UsoDaCategoriaPorOrcamentos implements UsoDaCategoria, Ordered {

    private final OrcamentoRepository orcamentos;

    public UsoDaCategoriaPorOrcamentos(OrcamentoRepository orcamentos) {
        this.orcamentos = orcamentos;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> uso(Long usuarioId, Collection<Long> categoriaIds) {
        long quantidade = orcamentos.countByUsuarioIdAndCategoriaIdIn(usuarioId, categoriaIds);
        return quantidade == 0 ? Optional.empty()
                : Optional.of(quantidade == 1 ? "1 limite de orçamento" : quantidade + " limites de orçamento");
    }

    @Override
    public int getOrder() {
        return 40;
    }
}
