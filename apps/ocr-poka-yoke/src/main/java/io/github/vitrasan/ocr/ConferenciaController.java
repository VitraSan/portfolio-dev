package io.github.vitrasan.ocr;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class ConferenciaController {

    /** @param vinValido nulo quando o esperado não tem tamanho de VIN */
    record Resposta(Conferencia conferencia, Boolean vinValido) { }

    private final LeitorDeEtiqueta leitor;

    ConferenciaController(LeitorDeEtiqueta leitor) {
        this.leitor = leitor;
    }

    @PostMapping("/api/conferir")
    Resposta conferir(@RequestParam MultipartFile imagem, @RequestParam String esperado) throws IOException {
        try (InputStream dados = imagem.getInputStream()) {
            Conferencia c = Conferencia.conferir(leitor.ler(ImagemEnviada.abrir(dados)), esperado);
            return new Resposta(c, c.esperado().length() == Vin.TAMANHO ? Vin.valido(c.esperado()) : null);
        }
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> imagemInvalida(ImagemEnviada.InvalidaException e) {
        return Map.of("erro", e.getMessage());
    }
}
