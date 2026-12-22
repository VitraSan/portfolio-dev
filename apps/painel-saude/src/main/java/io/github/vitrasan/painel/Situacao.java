package io.github.vitrasan.painel;

import java.time.Instant;
import java.util.List;

/** Fotografia imutável de um serviço, no formato que a tela consome. */
public record Situacao(
        String id,
        String nome,
        Estado estado,
        Checagem ultima,
        List<Long> historico,
        int falhasSeguidas,
        boolean podeReiniciar,
        Instant desde) {
}
