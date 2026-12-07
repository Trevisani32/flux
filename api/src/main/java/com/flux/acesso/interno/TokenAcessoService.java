package com.flux.acesso.interno;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenAcessoService {

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final PropriedadesAcesso propriedades;

    public TokenAcessoService(JwtEncoder jwtEncoder, Clock clock, PropriedadesAcesso propriedades) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.propriedades = propriedades;
    }

    public TokenAcessoEmitido emitir(Long usuarioId) {
        return emitir(usuarioId, null);
    }

    /** Fatia 08a: com {@code limite} (o vencimento da demonstração), o token não passa dele. */
    public TokenAcessoEmitido emitir(Long usuarioId, Instant limite) {
        Instant agora = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
        Instant padrao = agora.plus(propriedades.jwt().validadeAcesso());
        Instant expiraEm = limite != null && limite.isBefore(padrao) ? limite.truncatedTo(ChronoUnit.SECONDS) : padrao;
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(usuarioId.toString())
                .issuedAt(agora)
                .expiresAt(expiraEm)
                .build();
        String valor = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TokenAcessoEmitido(valor, expiraEm);
    }
}
