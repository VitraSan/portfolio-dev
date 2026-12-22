package io.github.vitrasan.rastreador.dominio;

import static io.github.vitrasan.rastreador.dominio.Estacao.MONTAGEM_1;
import static io.github.vitrasan.rastreador.dominio.Estacao.PINTURA;
import static io.github.vitrasan.rastreador.dominio.Estacao.SOLDA;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.vitrasan.rastreador.dominio.Linha.Carro;
import io.github.vitrasan.rastreador.dominio.Linha.Encerradas;
import io.github.vitrasan.rastreador.dominio.Linha.NaEstacao;
import io.github.vitrasan.rastreador.dominio.Linha.Posto;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LinhaTest {

    private static final Instant AGORA = Instant.parse("2026-03-02T10:00:00Z");

    private static NaEstacao carro(String numero, Estacao estacao, long segundos) {
        return new NaEstacao(numero, estacao, AGORA.minusSeconds(segundos));
    }

    private static Linha montar(List<NaEstacao> naLinha, List<Encerradas> encerradas) {
        return Linha.montar(naLinha, encerradas, 0, Duration.ofSeconds(90), AGORA);
    }

    private static Posto posto(Linha linha, Estacao estacao) {
        return linha.postos().get(estacao.ordinal());
    }

    @Test
    @DisplayName("linha vazia mostra as seis estações, sem média e sem gargalo")
    void vazia() {
        Linha l = montar(List.of(), List.of());
        assertThat(l.postos()).hasSize(6).allSatisfy(p -> {
            assertThat(p.carros()).isEmpty();
            assertThat(p.mediaSegundos()).isNull();
        });
        assertThat(l.gargalo()).isNull();
    }

    @ParameterizedTest(name = "{0} s com limite de 90 s: atrasado = {1}")
    @CsvSource({"0,false", "89,false", "90,false", "91,true"})
    void limiteDeAtraso(long segundos, boolean atrasado) {
        assertThat(posto(montar(List.of(carro("1", SOLDA, segundos)), List.of()), SOLDA).carros())
                .containsExactly(new Carro("1", segundos, atrasado));
    }

    @Test
    @DisplayName("relógio da estação adiantado aparece como zero, não como tempo negativo")
    void relogioAdiantado() {
        assertThat(posto(montar(List.of(carro("1", SOLDA, -30)), List.of()), SOLDA).carros())
                .containsExactly(new Carro("1", 0, false));
    }

    @Test
    @DisplayName("quem chegou primeiro aparece primeiro")
    void ordemDaFila() {
        assertThat(posto(montar(List.of(carro("B", SOLDA, 10), carro("A", SOLDA, 50)), List.of()), SOLDA).carros())
                .extracting(Carro::numero).containsExactly("A", "B");
    }

    @Test
    @DisplayName("gargalo é a estação de maior média acima do limite")
    void gargalo() {
        Linha l = montar(List.of(), List.of(new Encerradas(SOLDA, 10, 500), new Encerradas(PINTURA, 10, 950),
                new Encerradas(MONTAGEM_1, 10, 1_200)));
        assertThat(posto(l, SOLDA).mediaSegundos()).isEqualTo(50);
        assertThat(l.gargalo()).isEqualTo(MONTAGEM_1);
    }

    @Test
    @DisplayName("média igual ao limite ainda não é gargalo")
    void noLimite() {
        assertThat(montar(List.of(), List.of(new Encerradas(SOLDA, 10, 900))).gargalo()).isNull();
    }

    @Test
    @DisplayName("estação parada vira gargalo mesmo sem ninguém sair dela")
    void estacaoParada() {
        Linha l = montar(List.of(carro("1", PINTURA, 600), carro("2", PINTURA, 20)), List.of(new Encerradas(PINTURA, 1, 60)));
        assertThat(posto(l, PINTURA).mediaSegundos()).isEqualTo(330); // (600 + 60) / 2; o de 20 s ainda não conta
        assertThat(l.gargalo()).isEqualTo(PINTURA);
    }
}
