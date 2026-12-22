package io.github.vitrasan.turno;

import java.text.Normalizer;

/**
 * O sinal de grau (°, U+00B0) e o ordinal masculino (º, U+00BA) parecem iguais na tela, mas não são:
 * um filtro por "1º TURNO" não acha o registro gravado como "1° TURNO".
 */
public final class Ordinais {

    private Ordinais() {
    }

    /** "1°", "1º", "1o" e "1 º" viram "1º". */
    public static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFC)
                .replaceAll("(\\d)\\s*[°º˚]", "$1º")
                .replaceAll("(\\d)\\s*[ªᵃ]", "$1ª")
                .replaceAll("(\\d)o\\b", "$1º")
                .replaceAll("(\\d)a\\b", "$1ª");
    }
}
