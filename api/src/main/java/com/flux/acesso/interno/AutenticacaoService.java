package com.flux.acesso.interno;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.flux.acesso.interno.dto.SessaoResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AutenticacaoService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AutenticacaoService.class);

    private final UsuarioRepository usuarioRepository;
    private final TokenRenovacaoRepository tokenRenovacaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenAcessoService tokenAcessoService;
    private final UsuarioService usuarioService;
    private final Clock clock;
    private final PropriedadesAcesso propriedades;
    private final LimitesDaConta limites;
    private final String hashFicticio;

    public AutenticacaoService(UsuarioRepository usuarioRepository,
                               TokenRenovacaoRepository tokenRenovacaoRepository,
                               PasswordEncoder passwordEncoder,
                               TokenAcessoService tokenAcessoService,
                               UsuarioService usuarioService, Clock clock,
                               PropriedadesAcesso propriedades, LimitesDaConta limites) {
        this.usuarioRepository = usuarioRepository;
        this.tokenRenovacaoRepository = tokenRenovacaoRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenAcessoService = tokenAcessoService;
        this.usuarioService = usuarioService;
        this.clock = clock;
        this.propriedades = propriedades;
        this.limites = limites;
        this.hashFicticio = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public ResultadoAutenticacao entrar(String email, String senha, String ip) {
        String emailNormalizado = UsuarioService.normalizarEmail(email);
        limites.entrar(ip, emailNormalizado);
        Optional<Usuario> usuario = usuarioRepository.findByEmail(emailNormalizado);
        if (usuario.isEmpty()) {
            passwordEncoder.matches(senha, hashFicticio);
            throw new CredenciaisInvalidasException();
        }
        if (!passwordEncoder.matches(senha, usuario.get().getSenhaHash())) {
            throw new CredenciaisInvalidasException();
        }
        // Senha certa: a tentativa não conta para o limite.
        limites.devolverEntrar(ip, emailNormalizado);
        if (!usuario.get().emailConfirmado()) {
            throw new EmailNaoConfirmadoException();
        }
        return criarSessao(usuario.get());
    }

    @Transactional(noRollbackFor = SessaoInvalidaException.class)
    public ResultadoAutenticacao renovar(String tokenRenovacao) {
        if (tokenRenovacao == null || tokenRenovacao.isBlank()) {
            throw new SessaoInvalidaException();
        }

        String hash = hash(tokenRenovacao);
        TokenRenovacao token = tokenRenovacaoRepository.buscarComTravaPorHash(hash)
                .orElseThrow(SessaoInvalidaException::new);
        Instant agora = Instant.now(clock);
        if (token.getSubstituidoPor() != null) {
            tokenRenovacaoRepository.revogarTodosDoUsuario(token.getUsuarioId(), agora);
            LOGGER.warn("Reuso de token de renovação detectado; sessões do usuário {} revogadas", token.getUsuarioId());
            throw new SessaoInvalidaException();
        }
        if (token.getRevogadoEm() != null || !token.getExpiraEm().isAfter(agora)) {
            throw new SessaoInvalidaException();
        }

        Usuario usuario = usuarioRepository.findById(token.getUsuarioId())
                .orElseThrow(SessaoInvalidaException::new);
        if (usuario.demo() && !usuario.getDemoExpiraEm().isAfter(agora)) {
            throw new SessaoInvalidaException();
        }
        String novoValor = novoToken();
        Instant fim = fimDaSessao(usuario, agora);
        TokenRenovacao novoToken = tokenRenovacaoRepository.save(new TokenRenovacao(usuario.getId(), hash(novoValor), fim, agora));
        token.rotacionar(agora, novoToken.getId());
        return resultado(usuario, novoValor, agora, fim);
    }

    @Transactional
    public void sair(String tokenRenovacao) {
        if (tokenRenovacao == null || tokenRenovacao.isBlank()) {
            return;
        }
        tokenRenovacaoRepository.findByTokenHash(hash(tokenRenovacao))
                .filter(token -> token.getRevogadoEm() == null)
                .ifPresent(token -> token.revogar(Instant.now(clock)));
    }

    /** Também a sessão do usuário demo, aberta pelo módulo demo (Fatia 08a). */
    ResultadoAutenticacao criarSessao(Usuario usuario) {
        Instant agora = Instant.now(clock);
        String tokenRenovacao = novoToken();
        Instant fim = fimDaSessao(usuario, agora);
        tokenRenovacaoRepository.save(new TokenRenovacao(usuario.getId(), hash(tokenRenovacao), fim, agora));
        return resultado(usuario, tokenRenovacao, agora, fim);
    }

    /** Fatia 08a (decisão 9): a sessão da demonstração termina com ela; a do usuário comum, em 30 dias. */
    private Instant fimDaSessao(Usuario usuario, Instant agora) {
        Instant padrao = agora.plus(propriedades.renovacao().validade());
        return usuario.demo() && usuario.getDemoExpiraEm().isBefore(padrao) ? usuario.getDemoExpiraEm() : padrao;
    }

    private ResultadoAutenticacao resultado(Usuario usuario, String tokenRenovacao, Instant agora, Instant fim) {
        TokenAcessoEmitido tokenAcesso = tokenAcessoService.emitir(usuario.getId(), usuario.getDemoExpiraEm());
        SessaoResponse sessao = new SessaoResponse(tokenAcesso.valor(), tokenAcesso.expiraEm(), usuarioService.resposta(usuario));
        return new ResultadoAutenticacao(sessao, tokenRenovacao, Duration.between(agora, fim));
    }

    private String novoToken() {
        return Tokens.novoValor();
    }

    static String hash(String valor) {
        return Tokens.hash(valor);
    }
}
