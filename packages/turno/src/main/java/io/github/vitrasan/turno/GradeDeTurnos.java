package io.github.vitrasan.turno;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Grade de turnos da fábrica.
 *
 * <p>Problema real: o 3º turno começa às 23:00 e termina às 06:00 do dia seguinte. Um apontamento
 * feito às 00:30 de 02/03 pertence ao turno que começou em 01/03. O banco guarda o instante real
 * (02/03 00:30); as telas mostram o dia do turno (01/03).
 *
 * <p>Tudo aqui usa hora de parede ({@link LocalDateTime}), sem fuso, para o resultado não depender
 * do fuso da máquina que roda o código.
 */
public final class GradeDeTurnos {

    private static final int MINUTOS_DO_DIA = 24 * 60;

    private final List<Turno> turnos;

    /** Lacunas entre turnos são permitidas; sobreposição não. */
    public GradeDeTurnos(List<Turno> turnos) {
        if (turnos.isEmpty()) {
            throw new IllegalArgumentException("nenhum turno informado");
        }
        this.turnos = List.copyOf(turnos);
        recusarSobreposicao(this.turnos);
    }

    public static GradeDeTurnos de(Turno... turnos) {
        return new GradeDeTurnos(List.of(turnos));
    }

    /** Turno e dia operacional de um instante; vazio se cair numa lacuna da grade. */
    public Optional<Apontamento> apontar(LocalDateTime instante) {
        LocalTime hora = instante.toLocalTime();
        return turnos.stream()
                .filter(t -> t.contem(hora))
                .findFirst()
                .map(t -> {
                    // parte depois da meia-noite: o turno começou ontem
                    boolean comecouOntem = t.cruzaMeiaNoite() && hora.isBefore(t.inicio());
                    LocalDate dia = instante.toLocalDate();
                    return new Apontamento(t.nome(), comecouOntem ? dia.minusDays(1) : dia, instante);
                });
    }

    /**
     * Intervalo real de um dia operacional, para usar em consultas.
     * {@code instante >= inicio AND instante < fim} evita perder a madrugada.
     */
    public Janela janelaDoDia(LocalDate diaOperacional) {
        LocalTime primeiro = turnos.stream().map(Turno::inicio).min(LocalTime::compareTo).orElseThrow();
        LocalDateTime inicio = diaOperacional.atTime(primeiro);
        return new Janela(inicio, inicio.plusDays(1));
    }

    private static void recusarSobreposicao(List<Turno> turnos) {
        for (int minuto = 0; minuto < MINUTOS_DO_DIA; minuto++) {
            LocalTime hora = LocalTime.MIN.plusMinutes(minuto);
            List<Turno> ativos = turnos.stream().filter(t -> t.contem(hora)).toList();
            if (ativos.size() > 1) {
                throw new IllegalArgumentException("turnos \"%s\" e \"%s\" se sobrepõem às %s"
                        .formatted(ativos.get(0).nome(), ativos.get(1).nome(), hora));
            }
        }
    }
}
