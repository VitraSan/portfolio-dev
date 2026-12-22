package io.github.vitrasan.painel;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VerificadorHttpTest {

    private final CountDownLatch fim = new CountDownLatch(1);
    private HttpServer servidor;

    @BeforeEach
    void subir() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        for (int status : new int[] {200, 302, 500}) {
            servidor.createContext("/" + status, ex -> {
                ex.sendResponseHeaders(status, -1);
                ex.close();
            });
        }
        servidor.createContext("/trava", ex -> {
            try {
                fim.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ex.close();
        });
        servidor.start();
    }

    @AfterEach
    void derrubar() {
        fim.countDown();
        servidor.stop(0);
    }

    private Checagem checar(String caminho) {
        URI url = URI.create("http://127.0.0.1:%d%s".formatted(servidor.getAddress().getPort(), caminho));
        Duration timeout = Duration.ofMillis("/trava".equals(caminho) ? 100 : 5000);
        return new VerificadorHttp().checar(new Servico("x", "X", url, timeout, Duration.ofSeconds(1), List.of()));
    }

    @Test
    @DisplayName("checar contra servidor real: 200, redirecionamento, 500, timeout e porta fechada")
    void checarDeVerdade() {
        assertThat(checar("/200").ok()).isTrue();
        assertThat(checar("/302")).extracting(Checagem::ok, Checagem::status).containsExactly(true, 302);
        assertThat(checar("/500")).extracting(Checagem::ok, Checagem::erro).containsExactly(false, "HTTP 500");
        assertThat(checar("/trava").erro()).isEqualTo("sem resposta em 100 ms");
        servidor.stop(0);
        assertThat(checar("/200").erro()).isEqualTo("conexão recusada");
    }
}
