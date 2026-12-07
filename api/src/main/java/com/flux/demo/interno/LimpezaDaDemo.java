package com.flux.demo.interno;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A cada 15 minutos, as demonstrações vencidas saem, em cascata e sem e-mail (Fatia 08a, decisão 6). */
@Component
class LimpezaDaDemo {

    private final DemoService demoService;

    LimpezaDaDemo(DemoService demoService) {
        this.demoService = demoService;
    }

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT1M")
    void executar() {
        demoService.apagarVencidas();
    }
}
