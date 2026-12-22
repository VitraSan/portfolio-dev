package io.github.vitrasan.rastreador.dominio;

/** Estações da linha, na ordem em que o carro passa. */
public enum Estacao {
    SOLDA("Solda"),
    PINTURA("Pintura"),
    MONTAGEM_1("Montagem 1"),
    MONTAGEM_2("Montagem 2"),
    TESTE("Teste"),
    INSPECAO("Inspeção");

    private final String nome;

    Estacao(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    public boolean ultima() {
        return ordinal() == values().length - 1;
    }

    public Estacao proxima() {
        if (ultima()) {
            throw new IllegalStateException(nome + " é a última estação");
        }
        return values()[ordinal() + 1];
    }
}
