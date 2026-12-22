package io.github.vitrasan.rastreador.mensageria;

import io.github.vitrasan.rastreador.RastreadorProperties;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.EventoRecebido;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class Publicador {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String topico;

    Publicador(KafkaTemplate<String, String> kafka, JsonMapper json, RastreadorProperties config) {
        this.kafka = kafka;
        this.json = json;
        this.topico = config.topico();
    }

    /** A chave é o carro: os eventos dele caem sempre na mesma partição e são processados um por vez. */
    public CompletableFuture<?> publicar(Evento e) {
        return kafka.send(topico, e.carro(), json.writeValueAsString(EventoRecebido.de(e)));
    }

    /** Manda um texto qualquer, como faria um equipamento com defeito. */
    public CompletableFuture<?> publicarTexto(String carro, String texto) {
        return kafka.send(topico, carro, texto);
    }
}
