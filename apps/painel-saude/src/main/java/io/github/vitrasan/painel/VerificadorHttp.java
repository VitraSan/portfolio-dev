package io.github.vitrasan.painel;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
class VerificadorHttp implements Verificador {

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @Override
    public Checagem checar(Servico servico) {
        long inicio = System.nanoTime();
        HttpRequest pedido = HttpRequest.newBuilder(servico.url()).timeout(servico.timeout()).build();
        try {
            int status = http.send(pedido, HttpResponse.BodyHandlers.discarding()).statusCode();
            return Checagem.respondeu(status, ms(inicio));
        } catch (HttpTimeoutException e) {
            return Checagem.falhou(ms(inicio), "sem resposta em %d ms".formatted(servico.timeout().toMillis()));
        } catch (IOException e) {
            return Checagem.falhou(ms(inicio), "conexão recusada");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Checagem.falhou(ms(inicio), "checagem interrompida");
        }
    }

    private static long ms(long inicio) {
        return Duration.ofNanos(System.nanoTime() - inicio).toMillis();
    }
}
