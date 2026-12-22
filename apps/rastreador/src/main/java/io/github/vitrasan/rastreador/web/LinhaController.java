package io.github.vitrasan.rastreador.web;

import io.github.vitrasan.rastreador.acesso.Auditoria;
import io.github.vitrasan.rastreador.acesso.Auditoria.Acao;
import io.github.vitrasan.rastreador.acesso.Conta;
import io.github.vitrasan.rastreador.dados.Invalidos;
import io.github.vitrasan.rastreador.dados.Invalidos.Invalido;
import io.github.vitrasan.rastreador.dados.Rastreamento;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.EventoInvalido;
import io.github.vitrasan.rastreador.dominio.EventoRecebido;
import io.github.vitrasan.rastreador.dominio.Linha;
import io.github.vitrasan.rastreador.dominio.Trajeto;
import io.github.vitrasan.rastreador.mensageria.Publicador;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.common.KafkaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
class LinhaController {

    private static class OutraEstacao extends RuntimeException { }

    private final Rastreamento rastreamento;
    private final Invalidos invalidos;
    private final Publicador publicador;
    private final Transmissao transmissao;
    private final Auditoria auditoria;
    private final Clock relogio;

    LinhaController(Rastreamento rastreamento, Invalidos invalidos, Publicador publicador, Transmissao transmissao,
                    Auditoria auditoria, Clock relogio) {
        this.rastreamento = rastreamento;
        this.invalidos = invalidos;
        this.publicador = publicador;
        this.transmissao = transmissao;
        this.auditoria = auditoria;
        this.relogio = relogio;
    }

    /** 202: o Kafka guardou o evento, e o painel vai refletir em instantes. */
    @PostMapping("/eventos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, UUID> receber(@AuthenticationPrincipal Conta conta, @RequestBody EventoRecebido recebido)
            throws InterruptedException, ExecutionException, TimeoutException {
        Evento evento = recebido.comPadroes(relogio.instant()).validar(relogio.instant());
        if (!conta.podeRegistrarEm(evento.estacao())) {
            throw new OutraEstacao();
        }
        // antes de publicar: nenhum evento entra na linha sem deixar o nome de quem mandou
        auditoria.registrar(conta.getUsername(), Acao.EVENTO_ENVIADO,
                "carro %s: %s em %s".formatted(evento.carro(), evento.tipo(), evento.estacao()));
        publicador.publicar(evento).get(10, TimeUnit.SECONDS);
        return Map.of("id", evento.id());
    }

    @GetMapping("/linha")
    Linha linha() {
        return rastreamento.linha();
    }

    @GetMapping(path = "/linha/ao-vivo", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter aoVivo(@AuthenticationPrincipal Conta conta) {
        return transmissao.assinar(conta);
    }

    @GetMapping("/carros/{numero}")
    ResponseEntity<Trajeto> carro(@PathVariable String numero) {
        return ResponseEntity.of(rastreamento.trajeto(numero));
    }

    @GetMapping("/invalidos")
    List<Invalido> invalidos() {
        return invalidos.ultimos();
    }

    @ExceptionHandler
    ProblemDetail invalido(EventoInvalido e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail outraEstacao(OutraEstacao e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Você só pode registrar eventos da sua estação.");
    }

    @ExceptionHandler({ExecutionException.class, TimeoutException.class, KafkaException.class,
        org.springframework.kafka.KafkaException.class})
    ProblemDetail kafkaFora() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "O evento não foi confirmado. Envie de novo com o mesmo id: ele não será contado duas vezes.");
    }
}
