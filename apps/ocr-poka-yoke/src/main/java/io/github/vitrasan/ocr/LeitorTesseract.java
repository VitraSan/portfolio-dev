package io.github.vitrasan.ocr;

import java.awt.image.BufferedImage;
import java.io.File;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import net.sourceforge.tess4j.util.LoadLibs;
import org.springframework.stereotype.Component;

/** OCR local: os dados do idioma vêm dentro do jar do Tess4J, então nada é baixado em tempo de execução. */
@Component
class LeitorTesseract implements LeitorDeEtiqueta {

    private static final String CARACTERES = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-";

    private final File dados = LoadLibs.extractTessResources("tessdata");

    @Override
    public String ler(BufferedImage imagem) {
        Tesseract tesseract = new Tesseract(); // não é thread-safe: uma instância por leitura
        tesseract.setDatapath(dados.getPath());
        tesseract.setLanguage("eng");
        tesseract.setVariable("tessedit_char_whitelist", CARACTERES);
        tesseract.setVariable("user_defined_dpi", "150");
        try {
            return tesseract.doOCR(imagem);
        } catch (TesseractException e) {
            throw new IllegalStateException("falha no OCR", e);
        }
    }
}
