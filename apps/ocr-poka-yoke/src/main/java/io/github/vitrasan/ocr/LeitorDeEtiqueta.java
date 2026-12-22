package io.github.vitrasan.ocr;

import java.awt.image.BufferedImage;

@FunctionalInterface
public interface LeitorDeEtiqueta {

    String ler(BufferedImage imagem);
}
