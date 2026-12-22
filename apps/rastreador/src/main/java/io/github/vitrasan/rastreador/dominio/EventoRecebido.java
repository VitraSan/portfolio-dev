package io.github.vitrasan.rastreador.dominio;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;

/** O evento como chega de fora, com tudo em texto, para que cada erro tenha uma mensagem clara. */
public record EventoRecebido(String id, String carro, String estacao, String tipo, String quando) {

    /** Diferença aceitável entre o relógio da estação e o do servidor. */
    static final Duration TOLERANCIA = Duration.ofMinutes(5);
    private static final Instant MAIS_ANTIGO = Instant.parse("2000-01-01T00:00:00Z");
    private static final Pattern CARRO = Pattern.compile("[A-Z0-9-]{1,20}");
    private static final Pattern UUID_COMPLETO = Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

    public static EventoRecebido de(Evento e) {
        return new EventoRecebido(e.id().toString(), e.carro(), e.estacao().name(), e.tipo().name(), e.quando().toString());
    }

    /** Completa o que quem chama a API pode omitir. */
    public EventoRecebido comPadroes(Instant agora) {
        return new EventoRecebido(id == null ? UUID.randomUUID().toString() : id, carro, estacao, tipo,
                quando == null ? agora.toString() : quando);
    }

    public Evento validar(Instant agora) {
        if (id == null || !UUID_COMPLETO.matcher(id).matches()) {
            throw new EventoInvalido("id deve ser um UUID");
        }
        if (carro == null || !CARRO.matcher(carro).matches()) {
            throw new EventoInvalido("carro deve ter de 1 a 20 letras maiúsculas, números ou hífen");
        }
        return new Evento(UUID.fromString(id), carro, opcao(Estacao.class, "estacao", estacao),
                opcao(Evento.Tipo.class, "tipo", tipo), hora(agora));
    }

    private Instant hora(Instant agora) {
        Instant hora;
        try {
            // o PostgreSQL guarda microssegundos; cortar aqui evita comparar valores diferentes depois
            hora = Instant.parse(quando == null ? "" : quando).truncatedTo(ChronoUnit.MILLIS);
        } catch (DateTimeException e) {
            throw new EventoInvalido("quando deve ser uma data ISO-8601 com fuso, como 2026-01-31T10:00:00Z");
        }
        if (hora.isAfter(agora.plus(TOLERANCIA))) {
            throw new EventoInvalido("quando está no futuro");
        }
        if (hora.isBefore(MAIS_ANTIGO)) {
            throw new EventoInvalido("quando é antigo demais");
        }
        return hora;
    }

    private static <E extends Enum<E>> E opcao(Class<E> tipo, String campo, String valor) {
        return Arrays.stream(tipo.getEnumConstants())
                .filter(e -> e.name().equals(valor))
                .findFirst()
                .orElseThrow(() -> new EventoInvalido(
                        "%s deve ser um de %s".formatted(campo, Arrays.toString(tipo.getEnumConstants()))));
    }
}
