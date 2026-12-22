package io.github.vitrasan.rastreador.acesso;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Derruba a sessão de quem foi desativado, mudou de perfil ou trocou a senha. Sem isto, o acesso antigo continuaria
 * valendo até a pessoa sair por conta própria.
 */
class SessaoAtualizada extends OncePerRequestFilter {

    private final Usuarios usuarios;

    SessaoAtualizada(Usuarios usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        Authentication atual = SecurityContextHolder.getContext().getAuthentication();
        if (atual != null && atual.getPrincipal() instanceof Conta conta && !usuarios.continuaValendo(conta)) {
            HttpSession sessao = pedido.getSession(false);
            if (sessao != null) {
                sessao.invalidate();
            }
            SecurityContextHolder.clearContext();
        }
        cadeia.doFilter(pedido, resposta);
    }
}
