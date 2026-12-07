package com.flux.demo.interno;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code app.demo}: APP_DEMO, APP_DEMO_TETO, APP_DEMO_DURACAO e APP_DEMO_LIMITEPORIP (Fatia 08a, decisão 31). */
@ConfigurationProperties("app.demo")
public record PropriedadesDemo(boolean ligada, @DefaultValue("300") int teto, @DefaultValue("24h") Duration duracao,
                               @DefaultValue("true") boolean limitePorIp) {

    public PropriedadesDemo {
        if (teto < 1 || duracao.isNegative() || duracao.isZero()) {
            throw new IllegalArgumentException("app.demo.teto precisa ser positivo, e app.demo.duracao, maior que zero");
        }
    }
}
