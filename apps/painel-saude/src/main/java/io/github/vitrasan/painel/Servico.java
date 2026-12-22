package io.github.vitrasan.painel;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Serviço monitorado, vindo da configuração.
 *
 * @param url       endpoint de saúde; 2xx e 3xx contam como no ar
 * @param lento     acima disso o serviço está no ar, mas lento
 * @param reiniciar comando fixo de restart; vazio = o botão de reiniciar não aparece
 */
public record Servico(
        String id,
        String nome,
        URI url,
        @DefaultValue("3s") Duration timeout,
        @DefaultValue("1500ms") Duration lento,
        @DefaultValue List<String> reiniciar) {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]+");

    public Servico {
        if (id == null || !ID.matcher(id).matches()) {
            throw new IllegalArgumentException("id inválido: " + id);
        }
        if (url == null || url.getHost() == null) {
            throw new IllegalArgumentException("url inválida no serviço " + id + ": " + url);
        }
        reiniciar = List.copyOf(reiniciar);
    }

    public boolean podeReiniciar() {
        return !reiniciar.isEmpty();
    }
}
