package io.github.vitrasan.painel;

/** Resultado de uma chamada ao endpoint de saúde. {@code status} e {@code erro} podem ser nulos. */
public record Checagem(boolean ok, Integer status, long ms, String erro) {

    static Checagem respondeu(int status, long ms) {
        return status < 400 ? new Checagem(true, status, ms, null) : new Checagem(false, status, ms, "HTTP " + status);
    }

    static Checagem falhou(long ms, String erro) {
        return new Checagem(false, null, ms, erro);
    }
}
