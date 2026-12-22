package io.github.vitrasan.rehash;

import java.util.Locale;
import java.util.Optional;

/**
 * Migração de senha sem "dia D": o usuário com senha antiga entra normalmente e, nesse mesmo login,
 * a senha é regravada com scrypt. Ninguém precisa resetar a senha.
 *
 * <p>Regras que vieram de bug real:
 * <ul>
 *   <li>a migração nunca pode impedir o login: se gravar o hash novo falhar, o login segue;</li>
 *   <li>todo ponto que grava senha (troca, cadastro, reset) grava hash; senão a base volta a ter texto puro.</li>
 * </ul>
 */
public final class Autenticacao {

    /** Conferida quando o usuário não existe, para a resposta demorar o mesmo e não revelar quem existe. */
    private static final String HASH_FICTICIO = Hash.gerar("senha-ficticia-para-tempo");

    private final RepositorioDeUsuarios usuarios;

    public Autenticacao(RepositorioDeUsuarios usuarios) {
        this.usuarios = usuarios;
    }

    public ResultadoLogin entrar(String login, String senha) {
        Optional<Usuario> usuario = usuarios.buscar(normalizar(login));
        String armazenado = usuario.map(Usuario::senha).orElse(HASH_FICTICIO);
        Hash.Conferencia c = Hash.conferir(senha, armazenado);
        if (usuario.isEmpty() || !c.ok()) {
            return ResultadoLogin.NEGADO;
        }
        return c.precisaMigrar() ? migrar(usuario.get(), senha) : new ResultadoLogin.Entrou(false, Optional.empty());
    }

    public ResultadoLogin trocarSenha(String login, String atual, String nova) {
        ResultadoLogin r = entrar(login, atual);
        if (r instanceof ResultadoLogin.Entrou) {
            usuarios.gravarSenha(normalizar(login), Hash.gerar(nova));
        }
        return r;
    }

    private ResultadoLogin migrar(Usuario u, String senha) {
        try {
            usuarios.gravarSenha(u.login(), Hash.codificar(senha, Hash.Parametros.ATUAIS));
            return new ResultadoLogin.Entrou(true, Optional.empty());
        } catch (RuntimeException e) {
            return new ResultadoLogin.Entrou(false, Optional.of(String.valueOf(e.getMessage())));
        }
    }

    private static String normalizar(String login) {
        return login.strip().toLowerCase(Locale.ROOT);
    }
}
