package io.github.vitrasan.perf;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;

/** Argumentos opcionais: pessoas (padrão 2000) e dias (padrão 30). */
public final class Bench {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private Bench() {
    }

    public static void main(String[] args) throws Exception {
        int pessoas = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        int dias = args.length > 1 ? Integer.parseInt(args[1]) : 30;
        LocalDate dia = LocalDate.of(2026, 1, 15);
        try (Passagens p = new Passagens()) {
            System.out.printf(PT_BR, "gerando %d pessoas x %d dias...%n", pessoas, dias);
            p.popular(pessoas, dias);
            System.out.printf(PT_BR, "%,d passagens%n%n", p.total());
            double antes = medir("1. original (N+1, substr, sem indice)", 1, () -> p.lenta(dia));
            medir("2. reescrita, sem indice", 5, () -> p.rapida(dia));
            p.criarIndice();
            medir("3. original, com indice", 1, () -> p.lenta(dia));
            double depois = medir("4. reescrita, com indice", 5, () -> p.rapida(dia));
            System.out.printf(PT_BR, "%nganho total: %.0fx%n", antes / depois);
        }
    }

    /** Melhor de N, para o aquecimento da JVM não contar. */
    private static double medir(String nome, int vezes, Callable<List<Passagens.Linha>> consulta) throws Exception {
        double melhor = Double.MAX_VALUE;
        int linhas = 0;
        for (int i = 0; i < vezes; i++) {
            long t0 = System.nanoTime();
            linhas = consulta.call().size();
            melhor = Math.min(melhor, (System.nanoTime() - t0) / 1e6);
        }
        System.out.printf(PT_BR, "%-40s %,10.1f ms  (%d linhas)%n", nome, melhor, linhas);
        return melhor;
    }
}
