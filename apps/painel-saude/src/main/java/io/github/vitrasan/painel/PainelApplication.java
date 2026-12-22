package io.github.vitrasan.painel;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class PainelApplication {

    public static void main(String[] args) {
        SpringApplication.run(PainelApplication.class, args);
    }

    @Bean
    Monitor monitor(PainelProperties config, Verificador verificador, Executor executor) {
        return new Monitor(config, verificador, executor, Clock.systemUTC());
    }

    @Component
    record Agendador(Monitor monitor) {
        @Scheduled(fixedDelayString = "${painel.intervalo:5s}")
        void checar() {
            monitor.rodada();
        }
    }
}
