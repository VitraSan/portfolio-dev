package io.github.vitrasan.painel;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Guarda o estado de cada serviço. A rodada (agendador) e as requisições da tela rodam em threads diferentes. */
public class Monitor {

    private static final int TAMANHO_HISTORICO = 30;

    /** Resposta a um pedido de restart. */
    public sealed interface Reinicio {
        record Disparado() implements Reinicio { }

        record Recusado(String motivo) implements Reinicio { }

        record NaoExiste() implements Reinicio { }
    }

    private final PainelProperties config;
    private final Verificador verificador;
    private final Executor executor;
    private final Clock relogio;
    private final Map<String, Acompanhamento> servicos = new LinkedHashMap<>();

    public Monitor(PainelProperties config, Verificador verificador, Executor executor, Clock relogio) {
        this.config = config;
        this.verificador = verificador;
        this.executor = executor;
        this.relogio = relogio;
        for (Servico s : config.servicos()) {
            if (servicos.putIfAbsent(s.id(), new Acompanhamento(s, relogio.instant())) != null) {
                throw new IllegalArgumentException("id repetido: " + s.id());
            }
        }
    }

    public List<Situacao> situacao() {
        return servicos.values().stream().map(Acompanhamento::fotografar).toList();
    }

    public boolean alarme() {
        return situacao().stream().anyMatch(s -> s.estado() == Estado.FORA);
    }

    /** Checa todos em paralelo, cada um numa thread virtual: um serviço lento não atrasa os outros. */
    public void rodada() {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            servicos.values().forEach(a -> threads.submit(() -> a.registrar(verificador.checar(a.servico))));
        }
    }

    /** Restart só do comando configurado, nunca de algo vindo da requisição. */
    public Reinicio reiniciar(String id) {
        Acompanhamento a = servicos.get(id);
        return a == null ? new Reinicio.NaoExiste() : a.reiniciar();
    }

    private final class Acompanhamento {
        private final Servico servico;
        private final Deque<Long> historico = new ArrayDeque<>();
        private Estado estado = Estado.DESCONHECIDO;
        private Checagem ultima;
        private int falhasSeguidas;
        private Instant desde;
        private Instant ultimoReinicio;

        Acompanhamento(Servico servico, Instant agora) {
            this.servico = servico;
            this.desde = agora;
        }

        synchronized Situacao fotografar() {
            return new Situacao(servico.id(), servico.nome(), estado, ultima, new ArrayList<>(historico),
                    falhasSeguidas, servico.podeReiniciar(), desde);
        }

        synchronized void registrar(Checagem c) {
            ultima = c;
            historico.addLast(c.ok() ? c.ms() : -1);
            if (historico.size() > TAMANHO_HISTORICO) {
                historico.removeFirst();
            }
            falhasSeguidas = c.ok() ? 0 : falhasSeguidas + 1;

            Estado novo = Estado.classificar(c, servico.lento());
            boolean aindaNaoConfirmou = falhasSeguidas < config.falhasParaAlarme();
            if (novo == Estado.FORA && (aindaNaoConfirmou || estado == Estado.REINICIANDO)) {
                return;
            }
            mudarPara(novo);
        }

        synchronized Reinicio reiniciar() {
            if (!servico.podeReiniciar()) {
                return new Reinicio.Recusado("serviço sem comando de restart configurado");
            }
            Instant agora = relogio.instant();
            if (ultimoReinicio != null) {
                Duration falta = Duration.between(agora, ultimoReinicio.plus(config.esperaReinicio()));
                if (falta.isPositive()) {
                    long segundos = Math.ceilDiv(falta.toMillis(), 1000);
                    return new Reinicio.Recusado("aguarde %d s para reiniciar de novo".formatted(segundos));
                }
            }
            executor.executar(servico.reiniciar());
            ultimoReinicio = agora;
            mudarPara(Estado.REINICIANDO);
            return new Reinicio.Disparado();
        }

        private void mudarPara(Estado novo) {
            if (novo != estado) {
                estado = novo;
                desde = relogio.instant();
            }
        }
    }
}
