package com.flux.orcamento.interno;

import java.time.YearMonth;

import com.flux.compartilhado.seguranca.UsuarioAtual;
import com.flux.orcamento.interno.dto.CopiaResponse;
import com.flux.orcamento.interno.dto.LimitesResponse;
import com.flux.orcamento.interno.dto.OrcamentoResponse;
import com.flux.orcamento.interno.dto.SalvarLimitesRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orcamento")
public class OrcamentoController {

    private final UsuarioAtual usuarioAtual;
    private final OrcamentoService orcamento;

    public OrcamentoController(UsuarioAtual usuarioAtual, OrcamentoService orcamento) {
        this.usuarioAtual = usuarioAtual;
        this.orcamento = orcamento;
    }

    @GetMapping
    public OrcamentoResponse doMes(@RequestParam(required = false) YearMonth mes) {
        return orcamento.doMes(usuarioAtual.id(), mes);
    }

    @GetMapping("/limites")
    public LimitesResponse limites(@RequestParam YearMonth mes) {
        return orcamento.limites(usuarioAtual.id(), mes);
    }

    @PutMapping("/limites")
    public ResponseEntity<Void> salvar(@RequestParam YearMonth mes, @Valid @RequestBody SalvarLimitesRequest pedido) {
        orcamento.salvar(usuarioAtual.id(), mes, pedido);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/copia")
    public CopiaResponse copiar(@RequestParam YearMonth mes) {
        return orcamento.copiar(usuarioAtual.id(), mes);
    }
}
