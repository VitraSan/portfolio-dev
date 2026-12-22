package io.github.vitrasan.ocr;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Abre a imagem conferindo o tamanho antes de decodificar: um PNG de poucos KB pode ocupar GB na memória. */
final class ImagemEnviada {

    static final long MAX_PIXELS = 20_000_000;

    static final class InvalidaException extends RuntimeException {
        InvalidaException(String mensagem) {
            super(mensagem);
        }
    }

    private ImagemEnviada() {
    }

    static BufferedImage abrir(InputStream entrada) {
        try (ImageInputStream dados = ImageIO.createImageInputStream(entrada)) {
            Iterator<ImageReader> leitores = ImageIO.getImageReaders(dados);
            if (!leitores.hasNext()) {
                throw new InvalidaException("o arquivo não é uma imagem suportada");
            }
            ImageReader leitor = leitores.next();
            try {
                leitor.setInput(dados);
                if ((long) leitor.getWidth(0) * leitor.getHeight(0) > MAX_PIXELS) {
                    throw new InvalidaException("imagem grande demais");
                }
                return leitor.read(0);
            } finally {
                leitor.dispose();
            }
        } catch (IOException e) {
            throw new InvalidaException("imagem corrompida");
        }
    }
}
