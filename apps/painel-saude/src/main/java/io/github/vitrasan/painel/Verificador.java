package io.github.vitrasan.painel;

@FunctionalInterface
public interface Verificador {

    Checagem checar(Servico servico);
}
