package io.github.vitrasan.rastreador.dominio;

import java.time.Instant;

/**
 * Uma passagem do carro por uma estação.
 *
 * @param entrada        nula quando só a saída foi registrada
 * @param saida          nula enquanto o carro está na estação
 * @param saidaPresumida a saída não foi registrada: vale a hora da entrada na estação seguinte
 */
public record Passagem(Estacao estacao, Instant entrada, Instant saida, boolean saidaPresumida) {

    public boolean aberta() {
        return saida == null;
    }

    Passagem fechar(Instant quando, boolean presumida) {
        return new Passagem(estacao, entrada, quando, presumida);
    }
}
