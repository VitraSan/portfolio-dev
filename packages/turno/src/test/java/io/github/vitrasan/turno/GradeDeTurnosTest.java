package io.github.vitrasan.turno;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GradeDeTurnosTest {

    private static final GradeDeTurnos GRADE = GradeDeTurnos.de(
            Turno.de("1T", "06:00", "15:48"),
            Turno.de("2T", "15:48", "23:00"),
            Turno.de("3T", "23:00", "06:00"));

    private static Apontamento apontar(String instante) {
        return GRADE.apontar(LocalDateTime.parse(instante)).orElseThrow();
    }

    @Test
    @DisplayName("apontamento no meio do 1º turno fica no próprio dia")
    void meioDoTurno() {
        assertThat(apontar("2026-03-01T10:00")).isEqualTo(
                new Apontamento("1T", LocalDate.parse("2026-03-01"), LocalDateTime.parse("2026-03-01T10:00")));
    }

    @Test
    @DisplayName("00:00 exato pertence ao 3º turno do dia anterior")
    void meiaNoite() {
        Apontamento r = apontar("2026-03-02T00:00");
        assertThat(r.turno()).isEqualTo("3T");
        assertThat(r.diaOperacional()).isEqualTo("2026-03-01");
        assertThat(r.instante()).as("o instante real não pode ser alterado").isEqualTo("2026-03-02T00:00");
    }

    @ParameterizedTest(name = "{0} → {1} do dia {2}")
    @DisplayName("limites: início é inclusivo, fim é exclusivo")
    @CsvSource({
        "2026-03-01T15:47:59, 1T, 2026-03-01",
        "2026-03-01T15:48:00, 2T, 2026-03-01",
        "2026-03-01T22:59:59, 2T, 2026-03-01",
        "2026-03-01T23:00:00, 3T, 2026-03-01",
        "2026-03-02T05:59:59, 3T, 2026-03-01",
        "2026-03-02T06:00:00, 1T, 2026-03-02",
    })
    void limites(String instante, String turno, LocalDate dia) {
        assertThat(apontar(instante)).extracting(Apontamento::turno, Apontamento::diaOperacional).containsExactly(turno, dia);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("madrugada volta o dia na virada de ano e em 29/02")
    @CsvSource({
        "2027-01-01T02:00, 2026-12-31",
        "2028-03-01T01:00, 2028-02-29",
        "2026-03-01T01:00, 2026-02-28",
    })
    void viradas(String instante, LocalDate dia) {
        assertThat(apontar(instante).diaOperacional()).isEqualTo(dia);
    }

    @Test
    @DisplayName("instante em lacuna da grade não tem turno")
    void lacuna() {
        GradeDeTurnos comIntervalo = GradeDeTurnos.de(Turno.de("A", "07:00", "12:00"), Turno.de("B", "13:00", "17:00"));
        assertThat(comIntervalo.apontar(LocalDateTime.parse("2026-03-01T12:30"))).isEmpty();
    }

    @Test
    @DisplayName("grade com sobreposição ou vazia é recusada")
    void gradeInvalida() {
        assertThatThrownBy(() -> GradeDeTurnos.de(Turno.de("A", "06:00", "16:00"), Turno.de("B", "15:00", "23:00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("turnos \"A\" e \"B\" se sobrepõem às 15:00");
        assertThatThrownBy(() -> new GradeDeTurnos(List.of())).hasMessageContaining("nenhum turno");
    }

    @Test
    @DisplayName("janela do dia operacional inclui a madrugada seguinte")
    void janela() {
        assertThat(GRADE.janelaDoDia(LocalDate.parse("2026-03-01"))).isEqualTo(
                new Janela(LocalDateTime.parse("2026-03-01T06:00"), LocalDateTime.parse("2026-03-02T06:00")));
    }

    @Test
    @DisplayName("janela + apontar concordam para todos os minutos de 48 horas")
    void janelaConcordaComApontar() {
        LocalDate dia = LocalDate.parse("2026-03-01");
        Janela janela = GRADE.janelaDoDia(dia);
        LocalDateTime inicio = LocalDateTime.parse("2026-02-28T18:00");
        for (int m = 0; m < 48 * 60; m++) {
            LocalDateTime t = inicio.plusMinutes(m);
            boolean ehDoDia = GRADE.apontar(t).orElseThrow().diaOperacional().equals(dia);
            assertThat(ehDoDia).as(t.toString()).isEqualTo(janela.contem(t));
        }
    }
}
