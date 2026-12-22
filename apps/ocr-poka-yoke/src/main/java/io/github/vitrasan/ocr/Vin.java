package io.github.vitrasan.ocr;

import java.util.Optional;
import java.util.regex.Pattern;

/** Dígito verificador do VIN (posição 9, norma norte-americana; muitas montadoras usam em todo lugar). */
public final class Vin {

    public static final int TAMANHO = 17;
    private static final Pattern FORMATO = Pattern.compile("[A-HJ-NPR-Z0-9]{17}"); // sem I, O e Q
    private static final String LETRAS = "ABCDEFGHJKLMNPRSTUVWXYZ";
    private static final String VALORES = "12345678123457923456789";
    private static final int[] PESOS = {8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2};

    private Vin() {
    }

    /** Vazio quando o texto não tem formato de VIN. */
    public static Optional<Character> digitoVerificador(String texto) {
        String vin = Texto.limpar(texto);
        if (!FORMATO.matcher(vin).matches()) {
            return Optional.empty();
        }
        int soma = 0;
        for (int i = 0; i < TAMANHO; i++) {
            soma += valor(vin.charAt(i)) * PESOS[i];
        }
        int resto = soma % 11;
        return Optional.of(resto == 10 ? 'X' : Character.forDigit(resto, 10));
    }

    public static boolean valido(String texto) {
        return digitoVerificador(texto).filter(d -> d == Texto.limpar(texto).charAt(8)).isPresent();
    }

    private static int valor(char c) {
        return Character.getNumericValue(Character.isDigit(c) ? c : VALORES.charAt(LETRAS.indexOf(c)));
    }
}
