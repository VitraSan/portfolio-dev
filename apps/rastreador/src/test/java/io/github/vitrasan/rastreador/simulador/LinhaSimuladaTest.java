package io.github.vitrasan.rastreador.simulador;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.Linha.NaEstacao;
import io.github.vitrasan.rastreador.dominio.Passagem;
import io.github.vitrasan.rastreador.dominio.Trajeto;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LinhaSimuladaTest {

    private static final Instant INICIO = Instant.parse("2026-03-02T10:00:00Z");

    @Test
    @DisplayName("em 10 minutos: carros completam a linha na ordem, nenhuma estação lota e a Montagem 1 é a mais lenta")
    void dezMinutos() {
        LinhaSimulada linha = new LinhaSimulada(new Random(7), List.of(), 0);
        List<Evento> eventos = new ArrayList<>();
        for (int s = 0; s < 600; s++) {
            eventos.addAll(linha.avancar(INICIO.plusSeconds(s)));
            Map<Estacao, Long> ocupacao = trajetos(eventos).values().stream().flatMap(t -> t.atual().stream())
                    .collect(Collectors.groupingBy(Passagem::estacao, Collectors.counting()));
            assertThat(ocupacao.values()).allMatch(n -> n <= LinhaSimulada.VAGAS);
        }

        List<Trajeto> concluidos = trajetos(eventos).values().stream().filter(t -> t.concluidoEm().isPresent()).toList();
        assertThat(concluidos).hasSizeGreaterThan(50).allSatisfy(t ->
                assertThat(t.passagens()).extracting(Passagem::estacao).containsExactly(Estacao.values()));

        Map<Estacao, Double> medias = concluidos.stream().flatMap(t -> t.passagens().stream())
                .collect(Collectors.groupingBy(Passagem::estacao,
                        Collectors.averagingLong(p -> Duration.between(p.entrada(), p.saida()).toSeconds())));
        assertThat(medias).allSatisfy((e, m) -> assertThat(m).isLessThanOrEqualTo(medias.get(Estacao.MONTAGEM_1)));
    }

    @Test
    @DisplayName("depois de um reinício, continua os carros que estavam na linha e a numeração")
    void reinicio() {
        LinhaSimulada linha = new LinhaSimulada(new Random(7),
                List.of(new NaEstacao("0009", Estacao.INSPECAO, INICIO.minusSeconds(60))), 9);
        assertThat(linha.avancar(INICIO)).extracting(e -> e.carro() + " " + e.estacao() + " " + e.tipo())
                .containsExactly("0009 INSPECAO SAIDA", "0010 SOLDA ENTRADA");
    }

    private static Map<String, Trajeto> trajetos(List<Evento> eventos) {
        return eventos.stream().collect(Collectors.groupingBy(Evento::carro,
                Collectors.collectingAndThen(Collectors.toList(), Trajeto::de)));
    }
}
