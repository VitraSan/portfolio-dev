package io.github.vitrasan.rastreador.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Retrato da linha num instante: quem está onde, quem passou do limite e qual estação segura as outras. */
public record Linha(Instant agora, long limiteSegundos, List<Posto> postos, Estacao gargalo, long concluidos) {

    /** Carro que está numa estação. */
    public record NaEstacao(String carro, Estacao estacao, Instant entrada) { }

    /** Passagens já encerradas de uma estação, na janela observada. */
    public record Encerradas(Estacao estacao, long quantidade, double segundos) { }

    public record Posto(Estacao estacao, String nome, List<Carro> carros, Long mediaSegundos) { }

    public record Carro(String numero, long segundos, boolean atrasado) { }

    public static Linha montar(Collection<NaEstacao> naLinha, Collection<Encerradas> encerradas, long concluidos,
                               Duration limite, Instant agora) {
        Map<Estacao, Encerradas> historico = new EnumMap<>(Estacao.class);
        encerradas.forEach(e -> historico.put(e.estacao(), e));

        List<Posto> postos = Arrays.stream(Estacao.values()).map(estacao -> {
            List<Carro> carros = naLinha.stream()
                    .filter(c -> c.estacao() == estacao)
                    .sorted(Comparator.comparing(NaEstacao::entrada).thenComparing(NaEstacao::carro))
                    .map(c -> carro(c, limite, agora))
                    .toList();
            return new Posto(estacao, estacao.nome(), carros, media(historico.get(estacao), carros));
        }).toList();

        Estacao gargalo = postos.stream()
                .filter(p -> p.mediaSegundos() != null && p.mediaSegundos() > limite.toSeconds())
                .max(Comparator.comparing(Posto::mediaSegundos).thenComparing(p -> p.carros().size()))
                .map(Posto::estacao)
                .orElse(null);
        return new Linha(agora, limite.toSeconds(), postos, gargalo, concluidos);
    }

    private static Carro carro(NaEstacao c, Duration limite, Instant agora) {
        // relógio da estação adiantado não pode virar tempo negativo na tela
        Duration tempo = Duration.between(c.entrada(), agora);
        tempo = tempo.isNegative() ? Duration.ZERO : tempo;
        return new Carro(c.carro(), tempo.toSeconds(), tempo.compareTo(limite) > 0);
    }

    /**
     * Os carros atrasados entram na média mesmo sem ter saído. Sem isso, uma estação totalmente parada, de onde
     * ninguém sai, continuaria mostrando a média boa de antes.
     */
    private static Long media(Encerradas encerradas, List<Carro> carros) {
        List<Carro> atrasados = carros.stream().filter(Carro::atrasado).toList();
        long quantidade = atrasados.size() + (encerradas == null ? 0 : encerradas.quantidade());
        if (quantidade == 0) {
            return null;
        }
        double segundos = atrasados.stream().mapToLong(Carro::segundos).sum() + (encerradas == null ? 0 : encerradas.segundos());
        return Math.round(segundos / quantidade);
    }
}
