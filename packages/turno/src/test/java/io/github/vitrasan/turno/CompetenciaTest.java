package io.github.vitrasan.turno;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CompetenciaTest {

    @ParameterizedTest(name = "{0} com corte {1} → {2}")
    @DisplayName("competência 16 a 15, e mês civil com corte no dia 1")
    @CsvSource({
        "2026-03-15, 16, 2026-03, 2026-02-16, 2026-03-15",
        "2026-03-16, 16, 2026-04, 2026-03-16, 2026-04-15",
        "2026-12-20, 16, 2027-01, 2026-12-16, 2027-01-15",
        "2026-01-05, 16, 2026-01, 2025-12-16, 2026-01-15",
        "2028-02-10,  1, 2028-02, 2028-02-01, 2028-02-29",
        "2026-12-31,  1, 2026-12, 2026-12-01, 2026-12-31",
    })
    void calcula(LocalDate data, int corte, YearMonth mes, LocalDate inicio, LocalDate fim) {
        assertThat(Competencia.de(data, corte)).isEqualTo(new Competencia(mes, inicio, fim));
    }

    @ParameterizedTest
    @DisplayName("competência recusa corte inválido")
    @ValueSource(ints = {0, 29, 31})
    void corteInvalido(int corte) {
        LocalDate data = LocalDate.parse("2026-03-01");
        assertThatThrownBy(() -> Competencia.de(data, corte)).hasMessageContaining("diaCorte");
    }
}
