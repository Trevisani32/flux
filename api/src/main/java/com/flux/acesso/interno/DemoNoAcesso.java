package com.flux.acesso.interno;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.flux.acesso.UsuarioCriado;
import com.flux.acesso.UsuariosDaDemo;
import com.flux.compartilhado.erro.RecursoNaoEncontradoException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Fatia 08a (ADR 0026): o usuário demo no acesso, para o módulo demo. Roda na transação de quem chama. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class DemoNoAcesso implements UsuariosDaDemo {

    private final UsuarioRepository usuarioRepository;
    private final AutenticacaoService autenticacaoService;
    private final CookieRenovacao cookieRenovacao;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventos;

    public DemoNoAcesso(UsuarioRepository usuarioRepository, AutenticacaoService autenticacaoService,
                        CookieRenovacao cookieRenovacao, PasswordEncoder passwordEncoder, ApplicationEventPublisher eventos) {
        this.usuarioRepository = usuarioRepository;
        this.autenticacaoService = autenticacaoService;
        this.cookieRenovacao = cookieRenovacao;
        this.passwordEncoder = passwordEncoder;
        this.eventos = eventos;
    }

    @Override
    public void travarCriacao() {
        usuarioRepository.travarCriacaoDeDemos();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public long contarAtivas(Instant agora) {
        return usuarioRepository.contarDemosAtivas(agora);
    }

    @Override
    public long criar(Instant agora, Instant expiraEm) {
        String email = "demo-" + Tokens.hexAleatorio() + "@demo.invalid";
        Usuario usuario = Usuario.demo(email, passwordEncoder.encode(UUID.randomUUID().toString()), Termos.VERSAO, agora, expiraEm);
        usuarioRepository.saveAndFlush(usuario);
        eventos.publishEvent(new UsuarioCriado(usuario.getId()));
        return usuario.getId();
    }

    @Override
    public SessaoAberta abrirSessao(long usuarioId) {
        Usuario usuario = usuarioRepository.findById(usuarioId).filter(Usuario::demo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Demonstração não encontrada."));
        ResultadoAutenticacao resultado = autenticacaoService.criarSessao(usuario);
        return new SessaoAberta(resultado.sessao(),
                cookieRenovacao.criar(resultado.tokenRenovacao(), resultado.validadeDoCookie()).toString());
    }

    @Override
    public void encerrar(long usuarioId) {
        Usuario usuario = usuarioRepository.buscarComTravaPorId(usuarioId).filter(Usuario::demo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Demonstração não encontrada."));
        usuarioRepository.delete(usuario);
    }

    @Override
    public int apagarVencidas(Instant agora) {
        return usuarioRepository.apagarDemosVencidas(agora);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public Optional<Instant> criadaEm(long usuarioId) {
        return usuarioRepository.findById(usuarioId).filter(Usuario::demo).map(Usuario::getCriadoEm);
    }

    @Override
    public String cookieLimpo() {
        return cookieRenovacao.limpar().toString();
    }
}
