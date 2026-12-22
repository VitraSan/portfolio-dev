package io.github.vitrasan.sequencia;

import java.util.List;
import java.util.stream.IntStream;

/** Code 128 (conjunto B) implementado do zero: sem dependências, fácil de testar. */
public final class Code128 {

    /** Larguras de barra e espaço de cada símbolo, na ordem da tabela da norma. */
    static final List<String> PADROES = List.of(
            "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
            "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
            "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
            "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
            "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
            "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
            "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
            "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
            "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
            "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
            "114131", "311141", "411131", "211412", "211214", "211232", "2331112");

    private static final int START_B = 104;
    private static final int STOP = 106;

    private Code128() {
    }

    /** Valores dos símbolos: start, dados, dígito de verificação e stop. */
    public static List<Integer> valores(String texto) {
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("texto vazio");
        }
        int[] dados = texto.chars().map(Code128::valor).toArray();
        int soma = START_B + IntStream.range(0, dados.length).map(i -> dados[i] * (i + 1)).sum();
        return IntStream.concat(
                        IntStream.concat(IntStream.of(START_B), IntStream.of(dados)),
                        IntStream.of(soma % 103, STOP))
                .boxed()
                .toList();
    }

    /** Larguras alternadas barra/espaço/barra..., começando por barra, em módulos. */
    public static List<Integer> larguras(String texto) {
        return valores(texto).stream()
                .flatMap(v -> PADROES.get(v).chars().mapToObj(Character::getNumericValue))
                .toList();
    }

    private static int valor(int c) {
        if (c < 32 || c > 126) {
            throw new IllegalArgumentException("caractere não suportado no Code 128 B: '%c'".formatted(c));
        }
        return c - 32;
    }
}
