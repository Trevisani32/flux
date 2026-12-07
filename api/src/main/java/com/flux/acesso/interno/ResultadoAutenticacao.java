package com.flux.acesso.interno;

import java.time.Duration;

import com.flux.acesso.interno.dto.SessaoResponse;

/** {@code validadeDoCookie}: o Max-Age do cookie de renovação, o que falta para o token de renovação vencer. */
public record ResultadoAutenticacao(SessaoResponse sessao, String tokenRenovacao, Duration validadeDoCookie) {
}
