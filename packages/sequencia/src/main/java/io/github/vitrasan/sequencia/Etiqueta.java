package io.github.vitrasan.sequencia;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Conteúdo de uma etiqueta, independente do formato de saída.
 *
 * @param destaque imprime a faixa preta com o título em branco (usado em FALTANTE)
 */
public record Etiqueta(String titulo, String barcode, List<String> linhas, boolean destaque) {

    private static final Pattern SO_ZEROS = Pattern.compile("0+");
    private static final Pattern ASCII_IMPRIMIVEL = Pattern.compile("[\\x20-\\x7e]+");
    private static final int TAMANHO_MAXIMO = 40;

    public Etiqueta {
        titulo = titulo == null ? "" : titulo.strip();
        barcode = barcode == null ? "" : barcode.strip();
        linhas = linhas == null ? List.of() : List.copyOf(linhas);
    }

    public Etiqueta(String titulo, String barcode) {
        this(titulo, barcode, List.of(), false);
    }

    public static Etiqueta faltante(int seq) {
        String s = "%04d".formatted(seq);
        return new Etiqueta("FALTANTE " + s, "F" + s,
                List.of("Sequência não recebida do sistema de origem", "Conferir antes de abastecer a linha"), true);
    }

    /**
     * Motivo da recusa, se houver. Regras que nasceram de bugs reais: barcode vazio ou "0" saía
     * impresso como uma etiqueta válida e alguém colava na peça.
     */
    public Optional<String> problema() {
        if (barcode.isEmpty()) {
            return Optional.of("barcode vazio");
        }
        if (SO_ZEROS.matcher(barcode).matches()) {
            return Optional.of("barcode zerado");
        }
        if (!ASCII_IMPRIMIVEL.matcher(barcode).matches()) {
            return Optional.of("barcode com caractere fora do ASCII imprimível");
        }
        if (barcode.length() > TAMANHO_MAXIMO) {
            return Optional.of("barcode maior que %d caracteres".formatted(TAMANHO_MAXIMO));
        }
        return titulo.isEmpty() ? Optional.of("título vazio") : Optional.empty();
    }

    void exigirValida() {
        problema().ifPresent(p -> {
            throw new IllegalArgumentException(p);
        });
    }
}
