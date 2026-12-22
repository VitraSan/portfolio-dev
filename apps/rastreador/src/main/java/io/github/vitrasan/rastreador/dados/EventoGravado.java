package io.github.vitrasan.rastreador.dados;

import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Evento;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "evento")
class EventoGravado {

    @Id
    private UUID id;
    private String carro;
    @Enumerated(EnumType.STRING)
    private Estacao estacao;
    @Enumerated(EnumType.STRING)
    private Evento.Tipo tipo;
    private Instant quando;

    protected EventoGravado() { }

    Evento paraEvento() {
        return new Evento(id, carro, estacao, tipo, quando);
    }
}
