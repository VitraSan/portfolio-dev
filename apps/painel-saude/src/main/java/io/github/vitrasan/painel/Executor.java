package io.github.vitrasan.painel;

import java.util.List;

/** Dispara o comando de restart. Separado para os testes não criarem processos. */
@FunctionalInterface
public interface Executor {

    void executar(List<String> comando);
}
