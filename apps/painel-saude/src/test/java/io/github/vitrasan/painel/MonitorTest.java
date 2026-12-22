package io.github.vitrasan.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.vitrasan.painel.Monitor.Reinicio;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MonitorTest {

    private static final Checagem OK = Checagem.respondeu(200, 50);
    private static final Checagem FALHA = Checagem.falhou(10, "conexão recusada");

    private final Deque<Checagem> respostas = new ArrayDeque<>();
    private final List<List<String>> executados = new ArrayList<>();
    private final RelogioManual relogio = new RelogioManual();
    private final Monitor monitor = monitorDe(servico("api", List.of("java", "-jar", "x.jar")));

    private static final class RelogioManual extends Clock {
        private Instant agora = Instant.parse("2026-03-10T08:00:00Z");

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override
        public Instant instant() {
            return agora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private static Servico servico(String id, List<String> reiniciar) {
        return new Servico(id, "API", URI.create("http://127.0.0.1:1/health"), Duration.ofSeconds(1), Duration.ofMillis(1500), reiniciar);
    }

    private Monitor monitorDe(Servico... servicos) {
        var config = new PainelProperties(Duration.ofSeconds(5), 2, Duration.ofSeconds(30), List.of(servicos));
        return new Monitor(config, s -> respostas.isEmpty() ? OK : respostas.poll(), executados::add, relogio);
    }

    private Estado estadoDepoisDe(Checagem c) {
        respostas.add(c);
        monitor.rodada();
        return monitor.situacao().getFirst().estado();
    }

    @Test
    @DisplayName("classificar: no ar, lento e fora")
    void classificar() {
        Duration lento = Duration.ofMillis(1500);
        assertThat(Estado.classificar(Checagem.respondeu(200, 1500), lento)).isEqualTo(Estado.NO_AR);
        assertThat(Estado.classificar(Checagem.respondeu(200, 1501), lento)).isEqualTo(Estado.LENTO);
        assertThat(Estado.classificar(Checagem.respondeu(503, 1), lento)).isEqualTo(Estado.FORA);
        assertThat(Estado.classificar(FALHA, lento)).isEqualTo(Estado.FORA);
    }

    @Test
    @DisplayName("uma falha isolada não dispara alarme; duas seguidas disparam")
    void falhaIsolada() {
        assertThat(estadoDepoisDe(OK)).isEqualTo(Estado.NO_AR);
        assertThat(estadoDepoisDe(FALHA)).as("falha isolada").isEqualTo(Estado.NO_AR);
        assertThat(estadoDepoisDe(OK)).isEqualTo(Estado.NO_AR);
        assertThat(monitor.situacao().getFirst().falhasSeguidas()).isZero();
        assertThat(estadoDepoisDe(FALHA)).isEqualTo(Estado.NO_AR);
        assertThat(monitor.alarme()).isFalse();
        assertThat(estadoDepoisDe(FALHA)).isEqualTo(Estado.FORA);
        assertThat(monitor.alarme()).isTrue();
    }

    @Test
    @DisplayName("restart executa só o comando configurado e respeita a espera")
    void restart() {
        assertThat(monitor.reiniciar("api")).isEqualTo(new Reinicio.Disparado());
        assertThat(executados).containsExactly(List.of("java", "-jar", "x.jar"));
        relogio.avancar(Duration.ofSeconds(4));
        assertThat(monitor.reiniciar("api")).isEqualTo(new Reinicio.Recusado("aguarde 26 s para reiniciar de novo"));
        relogio.avancar(Duration.ofSeconds(26));
        assertThat(monitor.reiniciar("api")).isEqualTo(new Reinicio.Disparado());
        assertThat(executados).hasSize(2);
        assertThat(monitor.reiniciar("nao-existe")).isEqualTo(new Reinicio.NaoExiste());
        assertThat(monitorDe(servico("sem-comando", List.of())).reiniciar("sem-comando"))
                .isInstanceOf(Reinicio.Recusado.class);
    }

    @Test
    @DisplayName("comando que não executa não deixa o serviço preso em REINICIANDO")
    void comandoInvalido() {
        var config = new PainelProperties(Duration.ofSeconds(5), 2, Duration.ofSeconds(30),
                List.of(servico("api", List.of("comando-que-nao-existe-xyz"))));
        Monitor m = new Monitor(config, s -> OK, new ExecutorDeProcesso(), relogio);
        assertThatThrownBy(() -> m.reiniciar("api")).isInstanceOf(java.io.UncheckedIOException.class);
        assertThat(m.situacao().getFirst().estado()).isEqualTo(Estado.DESCONHECIDO);
    }

    @Test
    @DisplayName("serviço reiniciando continua REINICIANDO até voltar")
    void reiniciando() {
        monitor.reiniciar("api");
        for (int i = 0; i < 3; i++) {
            assertThat(estadoDepoisDe(FALHA)).isEqualTo(Estado.REINICIANDO);
        }
        assertThat(monitor.alarme()).isFalse();
        assertThat(estadoDepoisDe(OK)).isEqualTo(Estado.NO_AR);
    }

    @Test
    @DisplayName("histórico guarda só as últimas 30 checagens")
    void historico() {
        for (int i = 0; i < 35; i++) {
            monitor.rodada();
        }
        assertThat(monitor.situacao().getFirst().historico()).hasSize(30);
    }

    @Test
    @DisplayName("configuração inválida é recusada")
    void configuracaoInvalida() {
        assertThatThrownBy(() -> servico("A B", List.of())).hasMessageContaining("id inválido");
        assertThatThrownBy(() -> monitorDe(servico("a", List.of()), servico("a", List.of()))).hasMessage("id repetido: a");
        assertThatThrownBy(() -> new Servico("a", "x", URI.create("sem-host"), Duration.ZERO, Duration.ZERO, List.of()))
                .hasMessageContaining("url inválida");
    }
}
