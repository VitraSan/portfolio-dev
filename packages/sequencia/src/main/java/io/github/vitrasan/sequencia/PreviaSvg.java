package io.github.vitrasan.sequencia;

import java.util.List;

/** Prévia em SVG com o mesmo layout do ZPL, para conferir sem impressora. */
public final class PreviaSvg {

    private static final int MODULO = 2;

    private PreviaSvg() {
    }

    public static String gerar(Etiqueta e) {
        e.exigirValida();
        StringBuilder svg = new StringBuilder("""
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 812 406" width="406" height="203" \
                font-family="Arial, sans-serif" font-weight="bold">\
                <rect width="812" height="406" fill="#fff" stroke="#999"/>""");
        if (e.destaque()) {
            svg.append("<rect width=\"812\" height=\"90\"/>").append(texto(70, 60, " fill=\"#fff\"", e.titulo()));
        } else {
            svg.append(texto(70, 50, "", e.titulo()));
        }
        for (int i = 0; i < Math.min(e.linhas().size(), Zpl.MAX_LINHAS); i++) {
            svg.append(texto(138 + i * 40, 32, "", e.linhas().get(i)));
        }
        svg.append("<g>");
        List<Integer> larguras = Code128.larguras(e.barcode());
        int x = 30;
        for (int i = 0; i < larguras.size(); i++) {
            int largura = larguras.get(i) * MODULO;
            if (i % 2 == 0) { // posições pares são barras; ímpares, espaços
                svg.append("<rect x=\"%d\" y=\"240\" width=\"%d\" height=\"110\"/>".formatted(x, largura));
            }
            x += largura;
        }
        return svg.append("</g>").append(texto(385, 26, "", e.barcode())).append("</svg>").toString();
    }

    private static String texto(int y, int tamanho, String extra, String conteudo) {
        return "<text x=\"30\" y=\"%d\" font-size=\"%d\"%s>%s</text>".formatted(y, tamanho, extra, escapar(conteudo));
    }

    private static String escapar(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
