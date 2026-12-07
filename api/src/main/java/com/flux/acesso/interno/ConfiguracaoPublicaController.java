package com.flux.acesso.interno;

import com.flux.acesso.interno.dto.ConfiguracaoPublicaResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/publico")
public class ConfiguracaoPublicaController {

    private final PropriedadesConta propriedades;
    private final boolean demo;

    /** {@code app.demo.ligada} (APP_DEMO) é lida aqui: o acesso não depende do módulo demo (Fatia 08a). */
    public ConfiguracaoPublicaController(PropriedadesConta propriedades, @Value("${app.demo.ligada:false}") boolean demo) {
        this.propriedades = propriedades;
        this.demo = demo;
    }

    @GetMapping("/configuracao")
    public ConfiguracaoPublicaResponse configuracao() {
        return new ConfiguracaoPublicaResponse(propriedades.cadastroPublico(),
                new ConfiguracaoPublicaResponse.Controlador(propriedades.controlador().nome(),
                        propriedades.controlador().email()),
                Termos.VERSAO, demo);
    }
}
