package io.github.vitrasan.ocr;

import java.util.List;
import java.util.TreeSet;
import java.util.stream.IntStream;

/**
 * Resultado de comparar a leitura com o valor que deveria estar na etiqueta.
 *
 * @param lido       leitura já alinhada ao esperado; {@code _} onde o OCR perdeu um caractere
 * @param diferencas posições do esperado que não bateram
 * @param motivo     nulo quando confere
 */
public record Conferencia(boolean confere, String lido, String esperado, List<Integer> diferencas, String motivo) {

    /**
     * Alinha a leitura com o esperado: distância de edição com início e fim livres na leitura.
     * Lixo em volta é ignorado, e um caractere que o OCR perdeu conta como 1 diferença, em vez de
     * deslocar todo o resto.
     */
    public static Conferencia conferir(String lidoBruto, String esperadoBruto) {
        String esperado = Texto.limpar(esperadoBruto);
        String lido = Texto.limpar(lidoBruto);
        if (esperado.isEmpty()) {
            return new Conferencia(false, lido, esperado, List.of(), "valor esperado vazio");
        }
        if (lido.isEmpty()) {
            List<Integer> todas = IntStream.range(0, esperado.length()).boxed().toList();
            return new Conferencia(false, "", esperado, todas, "nada foi lido");
        }
        int[][] custo = custos(lido, esperado);
        return reconstruir(custo, lido, esperado);
    }

    /** custo[i][j]: menor custo de alinhar os i primeiros do esperado terminando na posição j da leitura. */
    private static int[][] custos(String lido, String esperado) {
        int[][] custo = new int[esperado.length() + 1][lido.length() + 1];
        for (int i = 1; i <= esperado.length(); i++) {
            custo[i][0] = i;
            for (int j = 1; j <= lido.length(); j++) {
                int trocado = custo[i - 1][j - 1] + custoDaTroca(lido, esperado, i, j);
                int perdido = custo[i - 1][j] + 1;
                int inventado = custo[i][j - 1] + 1;
                custo[i][j] = Math.min(trocado, Math.min(perdido, inventado));
            }
        }
        return custo;
    }

    private static Conferencia reconstruir(int[][] custo, String lido, String esperado) {
        int i = esperado.length();
        int j = melhorFim(custo[i]);
        char[] alinhado = new char[i];
        TreeSet<Integer> diferencas = new TreeSet<>();
        while (i > 0) {
            if (j > 0 && custo[i][j] == custo[i - 1][j - 1] + custoDaTroca(lido, esperado, i, j)) {
                boolean ok = custoDaTroca(lido, esperado, i, j) == 0;
                alinhado[i - 1] = ok ? esperado.charAt(i - 1) : lido.charAt(j - 1);
                if (!ok) {
                    diferencas.add(i - 1);
                }
                i--;
                j--;
            } else if (custo[i][j] == custo[i - 1][j] + 1) {
                alinhado[i - 1] = '_';
                diferencas.add(i - 1);
                i--;
            } else { // caractere a mais: marca a posição seguinte
                diferencas.add(i - 1);
                j--;
            }
        }
        String motivo = diferencas.isEmpty() ? null : diferencas.size() + " caractere(s) diferente(s)";
        return new Conferencia(diferencas.isEmpty(), new String(alinhado), esperado, List.copyOf(diferencas), motivo);
    }

    private static int custoDaTroca(String lido, String esperado, int i, int j) {
        return Texto.bate(lido.charAt(j - 1), esperado.charAt(i - 1)) ? 0 : 1;
    }

    private static int melhorFim(int[] ultimaLinha) {
        int melhor = 0;
        for (int k = 1; k < ultimaLinha.length; k++) {
            if (ultimaLinha[k] < ultimaLinha[melhor]) {
                melhor = k;
            }
        }
        return melhor;
    }
}
