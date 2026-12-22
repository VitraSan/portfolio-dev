package io.github.vitrasan.rastreador.web;

import io.github.vitrasan.rastreador.acesso.Conta;
import io.github.vitrasan.rastreador.acesso.Usuarios;
import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Linha;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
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

    /** Ao fim deste prazo o navegador reconecta sozinho, e a sessão é conferida e renovada. */
    private static final Duration DURACAO = Duration.ofMinutes(10);
    private static final long RECONECTAR_EM = 500;

    private record Painel(Conta conta, SseEmitter saida) { }

    private final List<Painel> paineis = new CopyOnWriteArrayList<>();
    private final Rastreamento rastreamento;
    private final Usuarios usuarios;

    Transmissao(Rastreamento rastreamento, Usuarios usuarios) {
        this.rastreamento = rastreamento;
        this.usuarios = usuarios;
    }

    SseEmitter assinar(Conta conta) {
        SseEmitter saida = new SseEmitter(DURACAO.toMillis());
        Painel painel = new Painel(conta, saida);
        saida.onCompletion(() -> paineis.remove(painel));
        saida.onTimeout(saida::complete);
        saida.onError(e -> paineis.remove(painel));
        enviar(painel, rastreamento.linha());
        paineis.add(painel);
        return saida;
    }

    @Scheduled(fixedDelayString = "${rastreador.transmissao}")
    void transmitir() {
        if (paineis.isEmpty()) {
            return;
        }
        Linha linha;
        Map<String, Integer> versoes;
        try {
            versoes = usuarios.versoes();
            linha = rastreamento.linha();
        } catch (RuntimeException e) {
            // sem envio, o próprio painel avisa que está desatualizado
            LOG.warn("não foi possível ler a linha: {}", e.toString());
            return;
        }
        for (Painel p : paineis) {
            // a conexão fica aberta por muito tempo: quem perdeu o acesso não pode continuar recebendo
            if (Integer.valueOf(p.conta().versao()).equals(versoes.get(p.conta().getUsername()))) {
                enviar(p, linha);
            } else {
                p.saida().complete();
            }
        }
    }

    /** Fecha também as outras abas. Se a pessoa tiver outra sessão válida, o navegador reconecta. */
    @EventListener
    void saiu(LogoutSuccessEvent e) {
        paineis.stream().filter(p -> p.conta().getUsername().equals(e.getAuthentication().getName()))
                .forEach(p -> p.saida().complete());
    }

    /** Conexão aberta impediria o servidor de encerrar. */
    @EventListener(ContextClosedEvent.class)
    void encerrar() {
        paineis.forEach(p -> p.saida().complete());
    }

    private void enviar(Painel painel, Linha linha) {
        try {
            painel.saida().send(SseEmitter.event().reconnectTime(RECONECTAR_EM).data(linha));
        } catch (IOException | IllegalStateException e) {
            paineis.remove(painel); // o painel foi fechado
        }
    }
}
