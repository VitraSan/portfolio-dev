package io.github.vitrasan.turno;

import java.time.LocalDateTime;

/** Intervalo real [inicio, fim) de um dia operacional. */
public record Janela(LocalDateTime inicio, LocalDateTime fim) {

    public boolean contem(LocalDateTime instante) {
        return !instante.isBefore(inicio) && instante.isBefore(fim);
    }
}
