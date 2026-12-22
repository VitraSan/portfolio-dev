package io.github.vitrasan.sequencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DetectorDeLacunasTest {

    private final DetectorDeLacunas detector = new DetectorDeLacunas();

    private List<Evento> receber(int... seqs) {
        return IntStream.of(seqs).mapToObj(detector::receber).toList();
    }

    @Test
    @DisplayName("fluxo contínuo não gera alerta")
    void continuo() {
        assertThat(receber(10, 11, 12)).containsExactly(new Evento.Primeiro(10), new Evento.Ok(11), new Evento.Ok(12));
        assertThat(detector.faltantes()).isEmpty();
    }

    @Test
    @DisplayName("salto gera lacuna com os números faltantes")
    void lacuna() {
        assertThat(receber(10, 11, 14)).last().isEqualTo(new Evento.Lacuna(14, List.of(12, 13)));
        assertThat(detector.faltantes()).containsExactly(12, 13);
    }

    @Test
    @DisplayName("número atrasado chega e sai da lista de faltantes")
    void atrasado() {
        assertThat(receber(10, 13, 11)).last().isEqualTo(new Evento.Atrasado(11));
        assertThat(detector.faltantes()).containsExactly(12);
    }

    @Test
    @DisplayName("virada 9999 → 1 não é lacuna")
    void virada() {
        receber(9998, 9999, 1, 2);
        assertThat(detector.faltantes()).isEmpty();
    }

    @Test
    @DisplayName("lacuna atravessando a virada")
    void lacunaNaVirada() {
        receber(9998, 2);
        assertThat(detector.faltantes()).containsExactly(9999, 1);
    }

    @Test
    @DisplayName("duplicado imediato e reenvio antigo são marcados como duplicados")
    void duplicados() {
        List<Evento> eventos = receber(5, 5, 6, 7, 5);
        assertThat(eventos.get(1)).isEqualTo(new Evento.Duplicado(5));
        assertThat(eventos.get(4)).isEqualTo(new Evento.Duplicado(5));
        assertThat(detector.faltantes()).isEmpty();
    }

    @Test
    @DisplayName("salto gigante é tratado como fora de ordem, não como 5000 faltantes")
    void foraDeOrdem() {
        assertThat(receber(100, 5100)).last().isEqualTo(new Evento.ForaDeOrdem(5100));
        assertThat(detector.faltantes()).isEmpty();
    }

    @Test
    @DisplayName("três voltas completas no contador não geram alerta falso")
    void variasVoltas() {
        DetectorDeLacunas curto = new DetectorDeLacunas(1, 200, 20);
        for (int i = 0; i < 600; i++) {
            Evento e = curto.receber(i % 200 + 1);
            assertThat(e).as("passo %d", i).isInstanceOfAny(Evento.Primeiro.class, Evento.Ok.class);
        }
    }

    @Test
    @DisplayName("entrada fora da faixa e configuração inválida são recusadas")
    void invalidos() {
        assertThatThrownBy(() -> detector.receber(0)).hasMessageContaining("fora da faixa 1..9999");
        assertThatThrownBy(() -> detector.receber(10_000)).hasMessageContaining("fora da faixa");
        assertThatThrownBy(() -> new DetectorDeLacunas(5, 5, 1)).hasMessage("faixa inválida");
        assertThatThrownBy(() -> new DetectorDeLacunas(1, 9, 0)).hasMessage("maxSalto inválido");
    }
}
