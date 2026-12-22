package io.github.vitrasan.rastreador.dominio;

/** A mensagem nunca vai ser aceita, por mais que se tente de novo. */
public class EventoInvalido extends RuntimeException {

    public EventoInvalido(String motivo) {
        super(motivo);
    }
}
