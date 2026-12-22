package io.github.vitrasan.rehash;

import java.util.Optional;

public interface RepositorioDeUsuarios {

    Optional<Usuario> buscar(String login);

    void gravarSenha(String login, String armazenado);
}
