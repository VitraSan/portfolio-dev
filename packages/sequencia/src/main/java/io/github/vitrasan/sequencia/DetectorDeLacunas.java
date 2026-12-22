package io.github.vitrasan.sequencia;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Detector de lacunas num fluxo numerado que dá a volta (ex.: 0001..9999 → 0001).
 *
 * <p>Problema real: o sistema que manda as sequências de produção às vezes pula um número. Ninguém
 * percebe até faltar uma peça na linha. O detector avisa no momento em que o salto acontece e retira
 * o aviso se o número atrasado chegar depois.
 *
 * <p>Não é thread-safe: use uma instância por fluxo.
 */
public final class DetectorDeLacunas {

    private final int min;
    private final int max;
    private final int maxSalto;
    private final int tamanho;
    private final Set<Integer> pendentes = new LinkedHashSet<>();
    private final Set<Integer> vistos = new HashSet<>();
    private Integer ultimo;

    public DetectorDeLacunas() {
        this(1, 9999, 50);
    }

    /** @param maxSalto saltos maiores que isso são chegada fora de ordem, não lacuna */
    public DetectorDeLacunas(int min, int max, int maxSalto) {
        if (min < 0 || max <= min) {
            throw new IllegalArgumentException("faixa inválida");
        }
        if (maxSalto < 1) {
            throw new IllegalArgumentException("maxSalto inválido");
        }
        this.min = min;
        this.max = max;
        this.maxSalto = maxSalto;
        this.tamanho = max - min + 1;
    }

    /** Números que ainda não chegaram, na ordem em que a falta foi percebida. */
    public List<Integer> faltantes() {
        return List.copyOf(pendentes);
    }

    public Evento receber(int seq) {
        if (seq < min || seq > max) {
            throw new IllegalArgumentException("sequência fora da faixa %d..%d: %d".formatted(min, max, seq));
        }
        if (pendentes.remove(seq)) {
            vistos.add(seq);
            return new Evento.Atrasado(seq);
        }
        if (ultimo == null) {
            avancarPara(seq);
            return new Evento.Primeiro(seq);
        }
        int salto = Math.floorMod(seq - ultimo, tamanho);
        if (salto == 0 || (salto > maxSalto && vistos.contains(seq))) {
            return new Evento.Duplicado(seq);
        }
        if (salto > maxSalto) {
            return new Evento.ForaDeOrdem(seq);
        }
        // Uma volta completa esquece o que foi visto há muito tempo.
        if (vistos.size() > tamanho / 2) {
            vistos.clear();
        }
        List<Integer> faltantes = new ArrayList<>();
        for (int n = proximo(ultimo); n != seq; n = proximo(n)) {
            faltantes.add(n);
            pendentes.add(n);
            vistos.remove(n);
        }
        avancarPara(seq);
        return faltantes.isEmpty() ? new Evento.Ok(seq) : new Evento.Lacuna(seq, faltantes);
    }

    private void avancarPara(int seq) {
        ultimo = seq;
        vistos.add(seq);
    }

    private int proximo(int n) {
        return n == max ? min : n + 1;
    }
}
