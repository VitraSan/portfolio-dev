package io.github.vitrasan.turno;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Faixa de horário de um turno.
 *
 * @param inicio inclusivo
 * @param fim    exclusivo; se for menor ou igual ao início, o turno cruza a meia-noite
 */
public record Turno(String nome, LocalTime inicio, LocalTime fim) {

    public Turno {
        Objects.requireNonNull(nome, "nome");
        Objects.requireNonNull(inicio, "inicio");
        Objects.requireNonNull(fim, "fim");
    }

    /** Atalho para montar a grade com texto: {@code Turno.de("3T", "23:00", "06:00")}. */
    public static Turno de(String nome, String inicio, String fim) {
        return new Turno(nome, LocalTime.parse(inicio), LocalTime.parse(fim));
    }

    public boolean cruzaMeiaNoite() {
        return !fim.isAfter(inicio);
    }

    boolean contem(LocalTime hora) {
        boolean depoisDoInicio = !hora.isBefore(inicio);
        boolean antesDoFim = hora.isBefore(fim);
        return cruzaMeiaNoite() ? depoisDoInicio || antesDoFim : depoisDoInicio && antesDoFim;
    }
}
