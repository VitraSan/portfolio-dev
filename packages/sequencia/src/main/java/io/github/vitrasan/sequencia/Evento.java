package io.github.vitrasan.sequencia;

import java.util.List;

/** O que aconteceu ao receber um número. Selado: o {@code switch} de quem usa é conferido pelo compilador. */
public sealed interface Evento {

    int seq();

    record Primeiro(int seq) implements Evento { }

    record Ok(int seq) implements Evento { }

    record Lacuna(int seq, List<Integer> faltantes) implements Evento {
        public Lacuna {
            faltantes = List.copyOf(faltantes);
        }
    }

    record Atrasado(int seq) implements Evento { }

    record Duplicado(int seq) implements Evento { }

    record ForaDeOrdem(int seq) implements Evento { }
}
