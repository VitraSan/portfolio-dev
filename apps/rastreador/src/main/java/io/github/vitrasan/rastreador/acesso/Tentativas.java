package io.github.vitrasan.rastreador.acesso;

import io.github.vitrasan.rastreador.acesso.Auditoria.Acao;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.authentication.event.InteractiveAuthenticationSuccessEvent;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
import org.springframework.stereotype.Component;

/** Reage aos avisos do Spring Security. Vale para a tela, para a API e para a troca de senha. */
@Component
class Tentativas {

    private final Usuarios usuarios;
    private final Auditoria auditoria;

    Tentativas(Usuarios usuarios, Auditoria auditoria) {
        this.usuarios = usuarios;
        this.auditoria = auditoria;
    }

    @EventListener
    void errou(AuthenticationFailureBadCredentialsEvent e) {
        usuarios.senhaErrada(e.getAuthentication().getName());
    }

    @EventListener
    void acertou(AuthenticationSuccessEvent e) {
        usuarios.senhaCerta(e.getAuthentication().getName());
    }

    /** Só a tela de login: a API se identifica a cada chamada e encheria a auditoria. */
    @EventListener
    void entrou(InteractiveAuthenticationSuccessEvent e) {
        auditoria.registrar(e.getAuthentication().getName(), Acao.ENTROU, "");
    }

    @EventListener
    void saiu(LogoutSuccessEvent e) {
        auditoria.registrar(e.getAuthentication().getName(), Acao.SAIU, "");
    }
}
