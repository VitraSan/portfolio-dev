package io.github.vitrasan.painel;

import java.time.Duration;

public enum Estado {
    NO_AR, LENTO, FORA, REINICIANDO, DESCONHECIDO;

    /** Regra pura: o que uma checagem isolada diz sobre o serviço. */
    static Estado classificar(Checagem c, Duration lento) {
        if (!c.ok()) {
            return FORA;
        }
        return c.ms() > lento.toMillis() ? LENTO : NO_AR;
    }
}
