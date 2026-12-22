package io.github.vitrasan.rastreador;

import static io.github.vitrasan.rastreador.dominio.Estacao.INSPECAO;
import static io.github.vitrasan.rastreador.dominio.Estacao.PINTURA;
import static io.github.vitrasan.rastreador.dominio.Estacao.SOLDA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.ENTRADA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.SAIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.vitrasan.rastreador.acesso.ContasIniciais;
import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.Passagem;
import io.github.vitrasan.rastreador.dominio.Trajeto;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Do Kafka ao banco e à API, com os dois de verdade. */
class RastreadorIT extends BaseIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired
    private Rastreamento rastreamento;
    @Autowired
    private JsonMapper json;

    private HttpResponse<String> get(String caminho) throws Exception {
        return HTTP.send(pedido(caminho).build(), BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String corpo) throws Exception {
        return HTTP.send(pedido("/api/eventos").header("content-type", "application/json")
                .POST(BodyPublishers.ofString(corpo)).build(), BodyHandlers.ofString());
    }

    private HttpRequest.Builder pedido(String caminho) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .header("authorization", basic("lider", ContasIniciais.SENHA_DEMO));
    }

    private Trajeto trajeto(String carro) {
        return rastreamento.trajeto(carro).orElseThrow();
    }

    @Test
    @DisplayName("evento entregue três vezes conta uma vez")
    void repetido() throws Exception {
        Evento entrada = evento("R1", SOLDA, ENTRADA, 60);
        Evento saida = evento("R1", SOLDA, SAIDA, 30);
        publicar(entrada, entrada, saida, entrada, saida);
        publicar(evento("R1", PINTURA, ENTRADA, 20)); // mesma partição: quando este chegar, os outros já passaram
        esperarEventos("R1", 3);
        assertThat(trajeto("R1").passagens()).containsExactly(
                new Passagem(SOLDA, entrada.quando(), saida.quando(), false),
                new Passagem(PINTURA, trajeto("R1").atual().orElseThrow().entrada(), null, false));
    }

    @Test
    @DisplayName("evento fora de ordem não faz o carro voltar de estação")
    void foraDeOrdem() throws Exception {
        publicar(evento("F1", PINTURA, ENTRADA, 10), evento("F1", SOLDA, SAIDA, 20), evento("F1", SOLDA, ENTRADA, 60));
        esperarEventos("F1", 3);
        assertThat(trajeto("F1").passagens()).extracting(Passagem::estacao).containsExactly(SOLDA, PINTURA);
        assertThat(trajeto("F1").atual()).map(Passagem::estacao).contains(PINTURA);
    }

    @Test
    @DisplayName("mensagem inválida vai para a fila separada, com o motivo, e não trava as seguintes")
    void invalida() throws Exception {
        for (String texto : List.of("{\"carro\":", "null", "{\"id\":\"x\"}", "\0")) {
            publicador.publicarTexto("I1", texto).get(10, TimeUnit.SECONDS);
        }
        publicador.publicarTexto("I1", null).get(10, TimeUnit.SECONDS);
        publicar(evento("I1", SOLDA, ENTRADA, 5));
        esperarEventos("I1", 1);

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(json.readTree(get("/api/invalidos").body()))
                        .extracting(n -> n.get("motivo").asString())
                        .containsExactlyInAnyOrder("a mensagem não é um JSON de evento", "mensagem vazia",
                                "id deve ser um UUID", "a mensagem não é um JSON de evento", "mensagem vazia"));
    }

    @Test
    @DisplayName("banco fora do ar por um instante: o evento espera e não se perde nem vira inválido")
    void bancoFora() throws Exception {
        banco.execute("alter table evento rename to evento_fora");
        try {
            publicar(evento("B1", SOLDA, ENTRADA, 5));
            Thread.sleep(2_000);
            assertThat(rastreamento.trajeto("B1")).isEmpty();
        } finally {
            banco.execute("alter table evento_fora rename to evento");
        }
        esperarEventos("B1", 1);
        assertThat(trajeto("B1").atual()).map(Passagem::estacao).contains(SOLDA);
        assertThat(get("/api/invalidos").body()).isEqualTo("[]");
    }

    @Test
    @DisplayName("sair da inspeção conclui o carro e o tira da linha")
    void conclusao() throws Exception {
        publicar(evento("C1", INSPECAO, ENTRADA, 60), evento("C1", INSPECAO, SAIDA, 10));
        esperarEventos("C1", 2);
        JsonNode linha = json.readTree(get("/api/linha").body());
        assertThat(linha.get("concluidos").asInt()).isEqualTo(1);
        assertThat(linha.get("postos").get(INSPECAO.ordinal()).get("carros")).isEmpty();
        assertThat(linha.get("postos").get(INSPECAO.ordinal()).get("mediaSegundos").asInt()).isEqualTo(50);
    }

    @Test
    @DisplayName("API aceita o evento, devolve o id e o mesmo id reenviado não duplica")
    void apiAceita() throws Exception {
        HttpResponse<String> r = post("{\"carro\":\"A1\",\"estacao\":\"SOLDA\",\"tipo\":\"ENTRADA\"}");
        assertThat(r.statusCode()).isEqualTo(202);
        String id = json.readTree(r.body()).get("id").asString();
        assertThat(post("{\"id\":\"%s\",\"carro\":\"A1\",\"estacao\":\"SOLDA\",\"tipo\":\"ENTRADA\"}".formatted(id)).statusCode())
                .isEqualTo(202);
        publicar(evento("A1", PINTURA, ENTRADA, 0));
        esperarEventos("A1", 2);
        assertThat(json.readTree(get("/api/carros/A1").body()).get("passagens")).hasSize(2);
    }

    @Test
    @DisplayName("API recusa evento errado com o motivo e responde 404 para carro desconhecido")
    void apiRecusa() throws Exception {
        HttpResponse<String> r = post("{\"carro\":\"A1\",\"estacao\":\"LAVAGEM\",\"tipo\":\"ENTRADA\"}");
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(json.readTree(r.body()).get("detail").asString()).startsWith("estacao deve ser um de [SOLDA");
        assertThat(post("{").statusCode()).isEqualTo(400);
        assertThat(get("/api/carros/NAO-EXISTE").statusCode()).isEqualTo(404);
    }

    @Test
    @DisplayName("quem abre a transmissão recebe na hora o estado atual completo")
    void aoVivo() throws Exception {
        publicar(evento("V1", SOLDA, ENTRADA, 5));
        esperarEventos("V1", 1);
        var r = HTTP.send(pedido("/api/linha/ao-vivo").build(), BodyHandlers.ofInputStream());
        try (BufferedReader leitor = new BufferedReader(new InputStreamReader(r.body()))) {
            String primeira = leitor.lines().filter(l -> l.startsWith("data:")).findFirst().orElseThrow();
            assertThat(primeira).contains("\"numero\":\"V1\"");
            assertThat(json.readTree(primeira.substring(5)).get("postos")).hasSize(6);
        }
    }
}
