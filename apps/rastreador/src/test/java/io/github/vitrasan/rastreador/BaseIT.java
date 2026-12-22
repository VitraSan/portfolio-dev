package io.github.vitrasan.rastreador;

import static org.awaitility.Awaitility.await;

import io.github.vitrasan.rastreador.acesso.ContasIniciais;
import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.Evento.Tipo;
import io.github.vitrasan.rastreador.mensageria.Publicador;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** As classes que herdam daqui dividem a mesma aplicação e os mesmos contêineres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "rastreador.transmissao=200ms", "rastreador.contas-demo=true", "rastreador.bloqueio=3s"})
@Import(Conteineres.class)
abstract class BaseIT {

    @LocalServerPort
    int porta;
    @Autowired
    Publicador publicador;
    @Autowired
    JdbcTemplate banco;
    @Autowired
    ContasIniciais contas;

    @BeforeEach
    void limpar() {
        banco.execute("truncate evento, passagem, carro, evento_invalido, usuario, auditoria");
        contas.criarDemo();
    }

    static String basic(String login, String senha) {
        return "Basic " + Base64.getEncoder().encodeToString((login + ":" + senha).getBytes(StandardCharsets.UTF_8));
    }

    static Evento evento(String carro, Estacao estacao, Tipo tipo, int segundosAtras) {
        return new Evento(UUID.randomUUID(), carro, estacao, tipo,
                Instant.now().minusSeconds(segundosAtras).truncatedTo(ChronoUnit.MILLIS));
    }

    void publicar(Evento... eventos) throws Exception {
        for (Evento e : eventos) {
            publicador.publicar(e).get(10, TimeUnit.SECONDS);
        }
    }

    void esperarEventos(String carro, int quantos) {
        await().atMost(Duration.ofSeconds(20)).until(() -> banco.queryForObject(
                "select count(*) from evento where carro = ?", Integer.class, carro) == quantos);
    }
}
