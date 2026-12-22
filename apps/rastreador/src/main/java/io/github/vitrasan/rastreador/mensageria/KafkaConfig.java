package io.github.vitrasan.rastreador.mensageria;

import io.github.vitrasan.rastreador.RastreadorProperties;
import io.github.vitrasan.rastreador.dominio.EventoInvalido;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
class KafkaConfig {

    static final String MOTIVO = "motivo";

    @Bean
    NewTopic topicoDeEventos(RastreadorProperties config) {
        return TopicBuilder.name(config.topico()).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic topicoDeInvalidos(RastreadorProperties config) {
        return TopicBuilder.name(config.topicoInvalidos()).partitions(1).replicas(1).build();
    }

    /**
     * Dois tipos de erro, dois destinos. Mensagem inválida vai direto para o tópico separado, porque tentar de novo não
     * conserta. Qualquer outra falha, como o banco fora do ar, é repetida até passar: desistir seria jogar fora um
     * evento bom.
     */
    @Bean
    DefaultErrorHandler tratamentoDeErro(KafkaTemplate<String, String> kafka, RastreadorProperties config) {
        DeadLetterPublishingRecoverer separar = new DeadLetterPublishingRecoverer(kafka,
                (mensagem, erro) -> new TopicPartition(config.topicoInvalidos(), -1));
        separar.setHeadersFunction((mensagem, erro) -> new RecordHeaders()
                .add(MOTIVO, motivo(erro).getBytes(StandardCharsets.UTF_8)));

        ExponentialBackOff espera = new ExponentialBackOff(500, 2);
        espera.setMaxInterval(10_000);
        DefaultErrorHandler tratamento = new DefaultErrorHandler(separar, espera);
        tratamento.addNotRetryableExceptions(EventoInvalido.class);
        return tratamento;
    }

    private static String motivo(Throwable erro) {
        for (Throwable e = erro; e != null; e = e.getCause()) {
            if (e instanceof EventoInvalido) {
                return e.getMessage();
            }
        }
        return erro.toString();
    }
}
