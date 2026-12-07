package com.flux.compartilhado.email;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EnvioDeEmailSmtpTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final EnvioDeEmailSmtp envio = new EnvioDeEmailSmtp(mailSender, new PropriedadesEmail("nao-responda@teste.local"));

    @Test
    void oDominioInvalidNuncaChegaAoServidor() {
        envio.enviar(new MensagemDeEmail(" Demo-0a1b2c3d4e5f6a7b@Demo.INVALID ", "Assunto", "<p>x</p>", "x"));

        verifyNoInteractions(mailSender);
    }

    @Test
    void oDestinatarioComumSegue() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));

        envio.enviar(new MensagemDeEmail("ana@teste.local", "Assunto", "<p>x</p>", "x"));

        verify(mailSender).send(any(MimeMessage.class));
    }
}
