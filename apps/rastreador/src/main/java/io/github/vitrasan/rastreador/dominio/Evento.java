package io.github.vitrasan.rastreador.dominio;

import java.time.Instant;
import java.util.UUID;

/** Um carro entrou ou saiu de uma estação. {@code quando} é a hora do fato, não a da chegada da mensagem. */
public record Evento(UUID id, String carro, Estacao estacao, Tipo tipo, Instant quando) {

    /** A ordem importa: no mesmo instante, a entrada é lida antes da saída. */
    public enum Tipo { ENTRADA, SAIDA }
}
