package io.github.vitrasan.turno;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Competência com dia de corte: com corte 16, de 16/02 a 15/03 é a competência 2026-03.
 *
 * @param mes mês em que a competência fecha
 */
public record Competencia(YearMonth mes, LocalDate inicio, LocalDate fim) {

    public static final int CORTE_PADRAO = 16;

    public static Competencia de(LocalDate data) {
        return de(data, CORTE_PADRAO);
    }

    /** diaCorte = 1 equivale ao mês civil. O máximo é 28, que existe em todos os meses. */
    public static Competencia de(LocalDate data, int diaCorte) {
        if (diaCorte < 1 || diaCorte > 28) {
            throw new IllegalArgumentException("diaCorte deve ficar entre 1 e 28");
        }
        YearMonth mesDoInicio = YearMonth.from(data);
        if (data.getDayOfMonth() < diaCorte) {
            mesDoInicio = mesDoInicio.minusMonths(1);
        }
        LocalDate inicio = mesDoInicio.atDay(diaCorte);
        LocalDate fim = inicio.plusMonths(1).minusDays(1);
        return new Competencia(YearMonth.from(fim), inicio, fim);
    }
}
