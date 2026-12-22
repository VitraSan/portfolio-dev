package io.github.vitrasan.rastreador.dominio;

import static io.github.vitrasan.rastreador.dominio.Estacao.INSPECAO;
import static io.github.vitrasan.rastreador.dominio.Estacao.MONTAGEM_1;
import static io.github.vitrasan.rastreador.dominio.Estacao.PINTURA;
import static io.github.vitrasan.rastreador.dominio.Estacao.SOLDA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.ENTRADA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.vitrasan.rastreador.dominio.Evento.Tipo;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TrajetoTest {

    private static final Instant INICIO = Instant.parse("2026-03-02T10:00:00Z");

    private static Instant min(int minutos) {
        return INICIO.plusSeconds(minutos * 60L);
    }

    private static Evento ev(Estacao estacao, Tipo tipo, int minuto) {
        return new Evento(UUID.randomUUID(), "0142", estacao, tipo, min(minuto));
    }

    @Test
    @DisplayName("sem eventos não há posição nem conclusão")
    void vazio() {
        Trajeto t = Trajeto.de(List.of());
        assertThat(t.atual()).isEmpty();
        assertThat(t.concluidoEm()).isEmpty();
    }

    @Test
    @DisplayName("entrada e saída formam uma passagem; a última entrada é a posição atual")
    void caminhoNormal() {
        Trajeto t = Trajeto.de(List.of(ev(SOLDA, ENTRADA, 0), ev(SOLDA, SAIDA, 2), ev(PINTURA, ENTRADA, 3)));
        assertThat(t.passagens()).containsExactly(
                new Passagem(SOLDA, min(0), min(2), false),
                new Passagem(PINTURA, min(3), null, false));
        assertThat(t.atual()).map(Passagem::estacao).contains(PINTURA);
    }

    @Test
    @DisplayName("evento atrasado entra no histórico sem fazer o carro voltar de estação")
    void eventoAtrasado() {
        Trajeto t = Trajeto.de(List.of(ev(PINTURA, ENTRADA, 3), ev(SOLDA, SAIDA, 2), ev(SOLDA, ENTRADA, 0)));
        assertThat(t.atual()).map(Passagem::estacao).contains(PINTURA);
        assertThat(t.passagens()).hasSize(2).first().isEqualTo(new Passagem(SOLDA, min(0), min(2), false));
    }

    @Test
    @DisplayName("qualquer ordem de chegada, com qualquer repetição, dá o mesmo trajeto")
    void ordemNaoImporta() {
        List<Evento> eventos = new ArrayList<>();
        int minuto = 0;
        for (Estacao e : Estacao.values()) {
            eventos.add(ev(e, ENTRADA, minuto));
            eventos.add(ev(e, SAIDA, minuto + 2));
            minuto += 2; // a saída e a entrada seguinte acontecem no mesmo instante
        }
        eventos.add(ev(PINTURA, ENTRADA, 20)); // retrabalho
        eventos.remove(4); // e uma leitura perdida
        Trajeto esperado = Trajeto.de(eventos);

        Random sorteio = new Random(42);
        for (int i = 0; i < 2_000; i++) {
            List<Evento> chegada = new ArrayList<>(eventos);
            for (int r = sorteio.nextInt(5); r > 0; r--) {
                chegada.add(eventos.get(sorteio.nextInt(eventos.size())));
            }
            Collections.shuffle(chegada, sorteio);
            assertThat(Trajeto.de(chegada)).isEqualTo(esperado);
        }
    }

    @Test
    @DisplayName("saída não registrada é presumida pela entrada seguinte")
    void saidaPerdida() {
        Trajeto t = Trajeto.de(List.of(ev(SOLDA, ENTRADA, 0), ev(PINTURA, ENTRADA, 3)));
        assertThat(t.passagens()).first().isEqualTo(new Passagem(SOLDA, min(0), min(3), true));
    }

    @Test
    @DisplayName("relógio da estação atrasado: a saída real substitui a presumida e o carro não volta")
    void saidaDepoisDaEntradaSeguinte() {
        Trajeto t = Trajeto.de(List.of(ev(SOLDA, ENTRADA, 0), ev(PINTURA, ENTRADA, 3), ev(SOLDA, SAIDA, 4)));
        assertThat(t.passagens()).first().isEqualTo(new Passagem(SOLDA, min(0), min(4), false));
        assertThat(t.atual()).map(Passagem::estacao).contains(PINTURA);
    }

    @Test
    @DisplayName("entrada não registrada: a passagem existe, mas sem tempo, e a aberta continua sendo a última")
    void entradaPerdida() {
        Trajeto t = Trajeto.de(List.of(ev(PINTURA, ENTRADA, 3), ev(SOLDA, SAIDA, 4)));
        assertThat(t.passagens()).containsExactly(
                new Passagem(SOLDA, null, min(4), false),
                new Passagem(PINTURA, min(3), null, false));
    }

    @Test
    @DisplayName("leitura dupla com outro id não reinicia a contagem nem cria outra passagem")
    void leituraDupla() {
        Trajeto t = Trajeto.de(List.of(ev(SOLDA, ENTRADA, 0), ev(SOLDA, ENTRADA, 1), ev(SOLDA, SAIDA, 2), ev(SOLDA, SAIDA, 3)));
        assertThat(t.passagens()).containsExactly(new Passagem(SOLDA, min(0), min(2), false));
    }

    @Test
    @DisplayName("retrabalho: o carro volta de verdade e ganha outra passagem")
    void retrabalho() {
        Trajeto t = Trajeto.de(List.of(ev(PINTURA, ENTRADA, 0), ev(PINTURA, SAIDA, 1),
                ev(MONTAGEM_1, ENTRADA, 2), ev(MONTAGEM_1, SAIDA, 3), ev(PINTURA, ENTRADA, 4)));
        assertThat(t.passagens()).extracting(Passagem::estacao).containsExactly(PINTURA, MONTAGEM_1, PINTURA);
        assertThat(t.atual()).map(Passagem::entrada).contains(min(4));
    }

    @Test
    @DisplayName("entrada e saída no mesmo instante fecham a passagem")
    void mesmoInstante() {
        assertThat(Trajeto.de(List.of(ev(SOLDA, SAIDA, 1), ev(SOLDA, ENTRADA, 1))).passagens())
                .containsExactly(new Passagem(SOLDA, min(1), min(1), false));
    }

    @Test
    @DisplayName("conclui ao sair da inspeção, e deixa de estar concluído se voltar para a linha")
    void conclusao() {
        List<Evento> eventos = new ArrayList<>(List.of(ev(INSPECAO, ENTRADA, 0)));
        assertThat(Trajeto.de(eventos).concluidoEm()).isEmpty();
        eventos.add(ev(INSPECAO, SAIDA, 2));
        assertThat(Trajeto.de(eventos).concluidoEm()).contains(min(2));
        eventos.add(ev(PINTURA, ENTRADA, 5));
        assertThat(Trajeto.de(eventos).concluidoEm()).isEmpty();
    }
}
