package io.github.vitrasan.ocr;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** API com um leitor de mentira: aqui interessa o contrato HTTP, não o OCR. */
@WebMvcTest(ConferenciaController.class)
class ConferenciaControllerTest {

    @TestConfiguration
    static class LeitorFixo {
        @Bean
        LeitorDeEtiqueta leitor() {
            return imagem -> "ABC-123\n";
        }
    }

    @Autowired
    private MockMvcTester mvc;

    private MvcTestResult enviar(byte[] imagem, String esperado) {
        return mvc.post().uri("/api/conferir").multipart()
                .file(new MockMultipartFile("imagem", imagem)).param("esperado", esperado).exchange();
    }

    private static byte[] png() throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", saida);
        return saida.toByteArray();
    }

    @Test
    @DisplayName("devolve a conferência e só avalia o VIN quando há 17 caracteres")
    void confere() throws IOException {
        assertThat(enviar(png(), "abc123")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"conferencia": {"confere": true, "lido": "ABC123", "esperado": "ABC123", "diferencas": [], "motivo": null},
                 "vinValido": null}""");
        assertThat(enviar(png(), "1M8GDM9AXKP042788")).hasStatusOk().bodyJson().extractingPath("vinValido").isEqualTo(true);
    }

    @Test
    @DisplayName("recusa arquivo que não é imagem e imagem com dimensão gigante")
    void imagemInvalida() throws IOException {
        assertThat(enviar("não sou imagem".getBytes(), "X")).hasStatus(400)
                .bodyJson().extractingPath("erro").isEqualTo("o arquivo não é uma imagem suportada");
        byte[] gigante = png();
        ByteBuffer.wrap(gigante).putInt(16, 100_000).putInt(20, 100_000); // largura e altura no cabeçalho IHDR
        assertThat(enviar(gigante, "X")).hasStatus(400).bodyJson().extractingPath("erro").asString().startsWith("imagem ");
    }
}
