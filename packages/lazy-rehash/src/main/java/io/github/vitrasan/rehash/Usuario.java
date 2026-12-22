package io.github.vitrasan.rehash;

/** @param senha valor armazenado: hash scrypt, MD5 antigo ou texto puro antigo */
public record Usuario(String login, String senha) {

    /** Nunca mostra a senha: records caem em log com facilidade. */
    @Override
    public String toString() {
        return "Usuario[login=%s]".formatted(login);
    }
}
