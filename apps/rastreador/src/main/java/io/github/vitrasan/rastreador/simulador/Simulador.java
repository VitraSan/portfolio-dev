package io.github.vitrasan.rastreador.simulador;

import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.mensageria.Publicador;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Alimenta a demonstração, inclusive com os defeitos da vida real: evento repetido, fora de ordem e ilegível. */
@Component
@ConditionalOnProperty("rastreador.simulador")
class Simulador {

    private final Random sorteio = new Random();
    private final Rastreamento rastreamento;
    private final Publicador publicador;
    private final Clock relogio;
    private LinhaSimulada linha;

    Simulador(Rastreamento rastreamento, Publicador publicador, Clock relogio) {
        this.rastreamento = rastreamento;
        this.publicador = publicador;
        this.relogio = relogio;
    }

    @Scheduled(initialDelay = 2_000, fixedDelay = 500)
    void avancar() {
        if (linha == null) {
            linha = new LinhaSimulada(sorteio, rastreamento.naLinha(), rastreamento.maiorNumero());
        }
        List<Evento> eventos = linha.avancar(relogio.instant().truncatedTo(ChronoUnit.MILLIS));
        (acontece(10) ? eventos.reversed() : eventos).forEach(e -> {
            publicador.publicar(e);
            if (acontece(10)) {
                publicador.publicar(e);
            }
        });
        if (acontece(1)) {
            publicador.publicarTexto(null, "{\"carro\":\"0001\",\"estacao\":\"SOL");
        }
    }

    private boolean acontece(int porCento) {
        return sorteio.nextInt(100) < porCento;
    }
}
