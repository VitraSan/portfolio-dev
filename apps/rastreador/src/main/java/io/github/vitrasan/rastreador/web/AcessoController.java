package io.github.vitrasan.rastreador.web;

import io.github.vitrasan.rastreador.acesso.AcessoInvalido;
import io.github.vitrasan.rastreador.acesso.Auditoria;
import io.github.vitrasan.rastreador.acesso.Conta;
import io.github.vitrasan.rastreador.acesso.Perfil;
import io.github.vitrasan.rastreador.acesso.Usuarios;
import io.github.vitrasan.rastreador.dominio.Estacao;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Quem pode chamar cada rota está em SegurancaConfig. */
@RestController
@RequestMapping("/api")
class AcessoController {

    record Eu(String login, String nome, Perfil perfil, Estacao estacao) { }

    record TrocaDeSenha(String atual, String nova) { }

    private final Usuarios usuarios;
    private final Auditoria auditoria;
    private final AuthenticationManager autenticacao;

    AcessoController(Usuarios usuarios, Auditoria auditoria, AuthenticationManager autenticacao) {
        this.usuarios = usuarios;
        this.auditoria = auditoria;
        this.autenticacao = autenticacao;
    }

    @GetMapping("/eu")
    Eu eu(@AuthenticationPrincipal Conta conta) {
        return new Eu(conta.getUsername(), conta.nome(), conta.perfil(), conta.estacao());
    }

    /** A senha atual passa pela mesma conferência do login, com o mesmo limite de tentativas. */
    @PostMapping("/eu/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void trocarSenha(@AuthenticationPrincipal Conta conta, @RequestBody TrocaDeSenha troca) {
        try {
            autenticacao.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(conta.getUsername(), troca.atual()));
        } catch (AuthenticationException e) {
            throw new AcessoInvalido("A senha atual não confere, ou houve erros demais e é preciso esperar um pouco.");
        }
        usuarios.trocarSenha(conta.getUsername(), troca.nova());
    }

    @GetMapping("/usuarios")
    List<Usuarios.Usuario> usuarios() {
        return usuarios.todos();
    }

    @PostMapping("/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    void criar(@AuthenticationPrincipal Conta conta, @RequestBody Usuarios.Novo novo) {
        usuarios.criar(conta.getUsername(), novo);
    }

    @PutMapping("/usuarios/{login}")
    ResponseEntity<Void> alterar(@AuthenticationPrincipal Conta conta, @PathVariable String login,
                                 @RequestBody Usuarios.Alteracao alteracao) {
        return usuarios.alterar(conta.getUsername(), login, alteracao)
                ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @GetMapping("/auditoria")
    List<Auditoria.Registro> auditoria() {
        return auditoria.ultimos();
    }

    @ExceptionHandler
    ProblemDetail invalido(AcessoInvalido e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
