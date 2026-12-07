package com.flux.demo.interno;

import com.flux.acesso.interno.ConfiguracaoPublicaController;
import com.flux.acesso.interno.PropriedadesConta;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/** Com APP_DEMO desligada, POST /api/auth/demo não existe (404 de rota inexistente) e a configuração pública diz demo=false. */
@WebMvcTest(controllers = {DemoController.class, ConfiguracaoPublicaController.class}, properties = "app.demo.ligada=false")
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@Import(DemoDesligadoTest.Config.class)
class DemoDesligadoTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void demoDesligadaRespondeComoRotaInexistente() {
        assertThat(mvc.post().uri("/api/auth/demo").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .hasStatus(404)
                .bodyJson().extractingPath("detail").isEqualTo("O recurso solicitado não existe.");
        assertThat(mvc.get().uri("/api/publico/configuracao"))
                .hasStatusOk()
                .bodyJson().extractingPath("demo").isEqualTo(false);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        PropriedadesConta propriedadesConta() {
            return new PropriedadesConta("http://localhost:4200", false, null, true);
        }
    }
}
