package io.github.vitrasan.rastreador.simulador;

import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.Evento.Tipo;
import io.github.vitrasan.rastreador.dominio.Linha.NaEstacao;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Linha fictícia: carros entram na solda e avançam quando terminam o trabalho e há vaga na estação seguinte.
 * A Montagem 1 é mais lenta de propósito, para existir um gargalo.
 */
class LinhaSimulada {

    static final int VAGAS = 4;
    private static final Duration ENTRE_CARROS = Duration.ofSeconds(5);

    private record EmTrabalho(String carro, Estacao estacao, Instant pronto) { }

    private final RandomGenerator sorteio;
    private final List<EmTrabalho> carros = new ArrayList<>();
    private int ultimoNumero;
    private Instant proximoCarro = Instant.MIN;

    /** Continua de onde a linha parou, para um reinício não abandonar carros no meio do caminho. */
    LinhaSimulada(RandomGenerator sorteio, Collection<NaEstacao> naLinha, int ultimoNumero) {
        this.sorteio = sorteio;
        this.ultimoNumero = ultimoNumero;
        naLinha.forEach(c -> carros.add(new EmTrabalho(c.carro(), c.estacao(), c.entrada().plus(duracao(c.estacao())))));
    }

    /** Eventos que aconteceram até {@code agora}. */
    List<Evento> avancar(Instant agora) {
        List<Evento> eventos = new ArrayList<>();
        // do fim para o começo da linha: quem sai abre vaga para quem vem atrás
        List<EmTrabalho> prontos = carros.stream().filter(c -> !c.pronto().isAfter(agora))
                .sorted(Comparator.comparing(EmTrabalho::estacao).reversed().thenComparing(EmTrabalho::pronto))
                .toList();
        for (EmTrabalho c : prontos) {
            if (c.estacao().ultima()) {
                carros.remove(c);
                eventos.add(evento(c.carro(), c.estacao(), Tipo.SAIDA, agora));
            } else if (temVaga(c.estacao().proxima())) {
                carros.remove(c);
                eventos.add(evento(c.carro(), c.estacao(), Tipo.SAIDA, agora));
                eventos.add(entrar(c.carro(), c.estacao().proxima(), agora));
            }
        }
        if (!proximoCarro.isAfter(agora) && temVaga(Estacao.SOLDA)) {
            ultimoNumero++;
            eventos.add(entrar("%04d".formatted(ultimoNumero), Estacao.SOLDA, agora));
            proximoCarro = agora.plus(ENTRE_CARROS);
        }
        return eventos;
    }

    private Evento entrar(String carro, Estacao estacao, Instant agora) {
        carros.add(new EmTrabalho(carro, estacao, agora.plus(duracao(estacao))));
        return evento(carro, estacao, Tipo.ENTRADA, agora);
    }

    private boolean temVaga(Estacao estacao) {
        return carros.stream().filter(c -> c.estacao() == estacao).count() < VAGAS;
    }

    private Duration duracao(Estacao estacao) {
        return estacao == Estacao.MONTAGEM_1
                ? Duration.ofMillis(sorteio.nextLong(14_000, 21_000))
                : Duration.ofMillis(sorteio.nextLong(6_000, 11_000));
    }

    private static Evento evento(String carro, Estacao estacao, Tipo tipo, Instant quando) {
        return new Evento(UUID.randomUUID(), carro, estacao, tipo, quando);
    }
}
