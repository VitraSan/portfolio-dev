package io.github.vitrasan.turno;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * @param diaOperacional dia em que o turno começou
 * @param instante       o instante real, sem alteração
 */
public record Apontamento(String turno, LocalDate diaOperacional, LocalDateTime instante) {
}
