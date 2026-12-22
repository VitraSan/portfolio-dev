package io.github.vitrasan.sequencia;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** ZPL para etiqueta de 4" x 2" a 203 dpi (812 x 406 pontos). */
public final class Zpl {

    static final int MAX_LINHAS = 3;

    private Zpl() {
    }

    public static String gerar(Etiqueta e) {
        e.exigirValida();
        List<String> partes = new ArrayList<>(List.of("^XA", "^CI28", "^PW812", "^LL406"));
        if (e.destaque()) {
            partes.add("^FO0,0^GB812,90,90^FS");
            partes.add("^FO30,20^A0N,60,60^FR" + campo(e.titulo()));
        } else {
            partes.add("^FO30,25^A0N,50,50" + campo(e.titulo()));
        }
        for (int i = 0; i < Math.min(e.linhas().size(), MAX_LINHAS); i++) {
            partes.add("^FO30,%d^A0N,32,32%s".formatted(110 + i * 40, campo(e.linhas().get(i))));
        }
        partes.add("^FO30,240^BY2^BCN,110,Y,N,N" + campo(e.barcode()));
        partes.add("^XZ");
        return String.join("\n", partes);
    }

    /** Campo com ^FH: ^, ~, _ e bytes fora do ASCII viram _XX para não quebrarem o comando. */
    static String campo(String texto) {
        StringBuilder saida = new StringBuilder("^FH^FD");
        for (byte b : texto.getBytes(StandardCharsets.UTF_8)) {
            int v = Byte.toUnsignedInt(b);
            boolean escapar = v < 0x20 || v > 0x7e || v == '^' || v == '~' || v == '_';
            saida.append(escapar ? "_%02X".formatted(v) : String.valueOf((char) v));
        }
        return saida.append("^FS").toString();
    }
}
