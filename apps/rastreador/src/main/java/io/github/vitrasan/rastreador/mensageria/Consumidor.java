package io.github.vitrasan.rastreador.mensageria;

import io.github.vitrasan.rastreador.dados.Invalidos;
import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.EventoInvalido;
import io.github.vitrasan.rastreador.dominio.EventoRecebido;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
class Consumidor {

    private static final Logger LOG = LoggerFactory.getLogger(Consumidor.class);

    private final Rastreamento rastreamento;
    private final Invalidos invalidos;
    private final JsonMapper json;
    private final Clock relogio;

    Consumidor(Rastreamento rastreamento, Invalidos invalidos, JsonMapper json, Clock relogio) {
        this.rastreamento = rastreamento;
        this.invalidos = invalidos;
        this.json = json;
        this.relogio = relogio;
    }

    /** O Kafka só considera a mensagem lida depois que este método termina, ou seja, depois do commit no banco. */
    @KafkaListener(topics = "${rastreador.topico}")
    void evento(ConsumerRecord<String, String> mensagem) {
        Evento evento = ler(mensagem.value());
        if (!rastreamento.registrar(evento)) {
            LOG.debug("evento repetido ignorado: {}", evento.id());
        }
    }

    @KafkaListener(topics = "${rastreador.topico-invalidos}", groupId = "rastreador-invalidos", concurrency = "1")
    void invalido(ConsumerRecord<String, String> mensagem) {
        Header motivo = mensagem.headers().lastHeader(KafkaConfig.MOTIVO);
        invalidos.gravar(mensagem.partition(), mensagem.offset(),
                motivo == null ? "motivo não informado" : new String(motivo.value(), StandardCharsets.UTF_8), mensagem.value());
    }

    private Evento ler(String texto) {
        EventoRecebido recebido;
        try {
            recebido = texto == null ? null : json.readValue(texto, EventoRecebido.class);
        } catch (JacksonException e) {
            throw new EventoInvalido("a mensagem não é um JSON de evento");
        }
        if (recebido == null) {
            throw new EventoInvalido("mensagem vazia");
        }
        return recebido.validar(relogio.instant());
    }
}
