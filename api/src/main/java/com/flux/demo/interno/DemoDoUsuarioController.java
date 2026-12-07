package com.flux.demo.interno;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.flux.compartilhado.seguranca.UsuarioAtual;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** /api/demo: o que só o usuário demo usa; para o usuário comum, 404 (Fatia 08a). Existe mesmo com APP_DEMO desligada. */
@RestController
@RequestMapping("/api/demo")
public class DemoDoUsuarioController {

    static final MediaType OFX = MediaType.parseMediaType("application/x-ofx");
    static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final DemoService demoService;
    private final UsuarioAtual usuarioAtual;

    public DemoDoUsuarioController(DemoService demoService, UsuarioAtual usuarioAtual) {
        this.demoService = demoService;
        this.usuarioAtual = usuarioAtual;
    }

    @PostMapping("/encerrar")
    public ResponseEntity<Void> encerrar() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, demoService.encerrar(usuarioAtual.id())).build();
    }

    /** Decisão 18: os dois extratos de exemplo do dia da demonstração. */
    @GetMapping("/exemplos")
    public List<ExemploResponse> exemplos() {
        return demoService.exemplos(usuarioAtual.id());
    }

    /** O arquivo do exemplo, para baixar ou para a tela mandar à revisão da importação. */
    @GetMapping("/exemplos/{nome}")
    public ResponseEntity<byte[]> exemplo(@PathVariable String nome) {
        ExemplosDaDemo.Arquivo arquivo = demoService.exemplo(usuarioAtual.id(), nome);
        return ResponseEntity.ok().contentType("CSV".equals(arquivo.formato()) ? CSV : OFX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(arquivo.nome(), StandardCharsets.UTF_8).build().toString())
                .body(arquivo.conteudo().getBytes(StandardCharsets.UTF_8));
    }
}
