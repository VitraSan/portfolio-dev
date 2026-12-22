package io.github.vitrasan.turno;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrdinaisTest {

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("normaliza ° (grau) e º (ordinal) para o mesmo texto")
    @CsvSource({
        "1° TURNO, 1º TURNO",
        "1º TURNO, 1º TURNO",
        "1 º TURNO, 1º TURNO",
        "2o turno, 2º turno",
        "3ª semana, 3ª semana",
        "temperatura 30 graus, temperatura 30 graus",
    })
    void normaliza(String entrada, String esperado) {
        assertThat(Ordinais.normalizar(entrada)).isEqualTo(esperado);
    }
}
