package io.github.vitrasan.rastreador.web;

import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Linha;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Manda o retrato completo da linha aos painéis abertos (Server-Sent Events).
 *
 * <p>Mandar sempre o estado inteiro, e não só a mudança, é o que permite fechar e abrir o painel sem perder nada.
 */
@Component
class Transmissao {

    private static final Logger LOG = LoggerFactory.getLogger(Transmissao.class);

    private final List<SseEmitter> paineis = new CopyOnWriteArrayList<>();
    private final Rastreamento rastreamento;

    Transmissao(Rastreamento rastreamento) {
        this.rastreamento = rastreamento;
    }

    SseEmitter assinar() {
        SseEmitter painel = new SseEmitter(0L);
        painel.onCompletion(() -> paineis.remove(painel));
        painel.onError(e -> paineis.remove(painel));
        enviar(painel, rastreamento.linha());
        paineis.add(painel);
        return painel;
    }

    @Scheduled(fixedDelayString = "${rastreador.transmissao}")
    void transmitir() {
        if (paineis.isEmpty()) {
            return;
        }
        Linha linha;
        try {
            linha = rastreamento.linha();
        } catch (RuntimeException e) {
            // sem envio, o próprio painel avisa que está desatualizado
            LOG.warn("não foi possível ler a linha: {}", e.toString());
            return;
        }
        paineis.forEach(p -> enviar(p, linha));
    }

    /** Conexão aberta impediria o servidor de encerrar. */
    @EventListener(ContextClosedEvent.class)
    void encerrar() {
        paineis.forEach(SseEmitter::complete);
    }

    private void enviar(SseEmitter painel, Linha linha) {
        try {
            painel.send(linha);
        } catch (IOException | IllegalStateException e) {
            paineis.remove(painel); // o painel foi fechado
        }
    }
}
