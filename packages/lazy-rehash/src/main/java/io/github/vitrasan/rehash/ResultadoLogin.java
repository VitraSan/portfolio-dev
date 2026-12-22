package io.github.vitrasan.rehash;

import java.util.Optional;

public sealed interface ResultadoLogin {

    /** @param avisoMigracao preenchido quando a senha estava certa, mas o hash novo não pôde ser gravado */
    record Entrou(boolean migrado, Optional<String> avisoMigracao) implements ResultadoLogin { }

    /** Mesma resposta para senha errada e usuário inexistente. */
    record Negado(String motivo) implements ResultadoLogin { }

    ResultadoLogin NEGADO = new Negado("credenciais inválidas");
}
