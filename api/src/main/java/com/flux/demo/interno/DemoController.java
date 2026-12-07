package com.flux.demo.interno;

import com.flux.acesso.UsuariosDaDemo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** POST /api/auth/demo: só existe com APP_DEMO=true; desligado, 404 de rota inexistente, como o cadastro (Fatia 08a). */
@RestController
@ConditionalOnBooleanProperty("app.demo.ligada")
public class DemoController {

    static final long ESPERA_DO_TETO = 15 * 60;

    private final DemoService demoService;

    public DemoController(DemoService demoService) {
        this.demoService = demoService;
    }

    /** Só JSON (o web manda {}): um formulário de outro site recebe 415 e não troca a sessão de quem já entrou. */
    @PostMapping(value = "/api/auth/demo", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> entrar(HttpServletRequest http) {
        UsuariosDaDemo.SessaoAberta sessao = demoService.criar(http.getRemoteAddr());
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, sessao.cookie()).body(sessao.corpo());
    }

    @ExceptionHandler(DemoCheiaException.class)
    public ResponseEntity<ProblemDetail> trataDemoCheia(DemoCheiaException ex) {
        ProblemDetail corpo = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        corpo.setTitle("Demonstração cheia");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ESPERA_DO_TETO))
                .body(corpo);
    }
}
