package io.github.vitrasan.rastreador.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EventoRecebidoTest {

    private static final Instant AGORA = Instant.parse("2026-03-02T10:00:00Z");
    private static final String ID = "7d9f0f0e-1c7b-4c1e-9f55-0a4f5b1d2c3e";

    @Test
    @DisplayName("evento correto é aceito, com a hora em milissegundos")
    void valido() {
        assertThat(new EventoRecebido(ID, "0142", "SOLDA", "ENTRADA", "2026-03-02T06:59:59.123456789-03:00").validar(AGORA))
                .isEqualTo(new Evento(UUID.fromString(ID), "0142", Estacao.SOLDA, Evento.Tipo.ENTRADA,
                        Instant.parse("2026-03-02T09:59:59.123Z")));
    }

    @ParameterizedTest(name = "{5}")
    @CsvSource(nullValues = "-", value = {
        "-,0142,SOLDA,ENTRADA,2026-03-02T10:00:00Z,id deve ser um UUID",
        "1-1-1-1-1,0142,SOLDA,ENTRADA,2026-03-02T10:00:00Z,id deve ser um UUID",
        ID + ",-,SOLDA,ENTRADA,2026-03-02T10:00:00Z,carro deve ter",
        ID + ",'',SOLDA,ENTRADA,2026-03-02T10:00:00Z,carro deve ter",
        ID + ",<b>1</b>,SOLDA,ENTRADA,2026-03-02T10:00:00Z,carro deve ter",
        ID + ",123456789012345678901,SOLDA,ENTRADA,2026-03-02T10:00:00Z,carro deve ter",
        ID + ",0142,solda,ENTRADA,2026-03-02T10:00:00Z,estacao deve ser um de",
        ID + ",0142,SOLDA,-,2026-03-02T10:00:00Z,tipo deve ser um de",
        ID + ",0142,SOLDA,ENTRADA,-,quando deve ser",
        ID + ",0142,SOLDA,ENTRADA,2026-03-02T10:00:00,quando deve ser",
        ID + ",0142,SOLDA,ENTRADA,2026-02-30T10:00:00Z,quando deve ser",
        ID + ",0142,SOLDA,ENTRADA,2026-03-02T10:05:01Z,quando está no futuro",
        ID + ",0142,SOLDA,ENTRADA,-1000000000-01-01T00:00:00Z,quando é antigo demais"})
    void invalidos(String id, String carro, String estacao, String tipo, String quando, String motivo) {
        assertThatThrownBy(() -> new EventoRecebido(id, carro, estacao, tipo, quando).validar(AGORA))
                .isInstanceOf(EventoInvalido.class).hasMessageStartingWith(motivo);
    }

    @Test
    @DisplayName("cinco minutos de diferença de relógio são tolerados")
    void tolerancia() {
        assertThat(new EventoRecebido(ID, "0142", "SOLDA", "SAIDA", "2026-03-02T10:05:00Z").validar(AGORA).quando())
                .isEqualTo("2026-03-02T10:05:00Z");
    }

    @Test
    @DisplayName("a API pode omitir id e hora; o que veio preenchido é mantido")
    void padroes() {
        Evento e = new EventoRecebido(null, "0142", "SOLDA", "ENTRADA", null).comPadroes(AGORA).validar(AGORA);
        assertThat(e.quando()).isEqualTo(AGORA);
        EventoRecebido completo = new EventoRecebido(ID, "0142", "SOLDA", "ENTRADA", "2026-03-02T09:00:00Z");
        assertThat(completo.comPadroes(AGORA)).isEqualTo(completo);
        assertThat(EventoRecebido.de(completo.validar(AGORA))).isEqualTo(completo);
    }
}
