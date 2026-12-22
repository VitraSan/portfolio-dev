package io.github.vitrasan.painel;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param intervalo       tempo entre duas rodadas de checagem
 * @param falhasParaAlarme falhas seguidas antes de declarar FORA (evita alarme por um pacote perdido)
 * @param esperaReinicio  tempo mínimo entre dois restarts do mesmo serviço
 */
@ConfigurationProperties("painel")
public record PainelProperties(
        @DefaultValue("5s") Duration intervalo,
        @DefaultValue("2") int falhasParaAlarme,
        @DefaultValue("30s") Duration esperaReinicio,
        @DefaultValue List<Servico> servicos) {
}
