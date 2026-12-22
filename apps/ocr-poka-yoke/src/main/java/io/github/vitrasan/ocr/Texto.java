package io.github.vitrasan.ocr;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/** Limpeza da leitura e trocas típicas do OCR em etiqueta: dígito lido como letra e vice-versa. */
final class Texto {

    private static final Map<Character, Character> PARA_DIGITO = Map.of(
            'O', '0', 'Q', '0', 'D', '0', 'I', '1', 'L', '1', 'T', '1', 'Z', '2', 'S', '5', 'B', '8', 'G', '6');
    private static final Map<Character, Character> PARA_LETRA = Map.of(
            '0', 'O', '1', 'I', '2', 'Z', '5', 'S', '8', 'B', '6', 'G');

    private Texto() {
    }

    /** Tira acento, espaço e pontuação e deixa maiúsculo. */
    static String limpar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKD).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    /** Bate se for igual ou se for a confusão conhecida para o tipo (dígito ou letra) que o esperado pede ali. */
    static boolean bate(char lido, char esperado) {
        return lido == esperado || corrigir(lido, esperado) == esperado;
    }

    /** Onde o esperado tem dígito, letra parecida vira dígito, e vice-versa. Letra por letra nunca é corrigida. */
    static char corrigir(char lido, char esperado) {
        return (Character.isDigit(esperado) ? PARA_DIGITO : PARA_LETRA).getOrDefault(lido, lido);
    }
}
