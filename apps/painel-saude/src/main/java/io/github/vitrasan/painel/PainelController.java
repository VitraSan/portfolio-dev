package io.github.vitrasan.painel;

import io.github.vitrasan.painel.Monitor.Reinicio;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class PainelController {

    record Status(boolean alarme, List<Situacao> servicos) { }

    private final Monitor monitor;

    PainelController(Monitor monitor) {
        this.monitor = monitor;
    }

    @GetMapping("/status")
    ResponseEntity<Status> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Status(monitor.alarme(), monitor.situacao()));
    }

    /** Exige cabeçalho próprio: um formulário de outro site não consegue enviá-lo sem CORS. */
    @PostMapping("/servicos/{id}/reiniciar")
    ResponseEntity<Map<String, Object>> reiniciar(
            @PathVariable String id,
            @RequestHeader(name = "x-confirmar", required = false) String confirmar) {
        if (!"sim".equals(confirmar)) {
            return erro(HttpStatus.PRECONDITION_REQUIRED, "confirmação obrigatória");
        }
        return switch (monitor.reiniciar(id)) {
            case Reinicio.Disparado d -> ResponseEntity.accepted().body(Map.of("ok", true));
            case Reinicio.Recusado r -> erro(HttpStatus.CONFLICT, r.motivo());
            case Reinicio.NaoExiste n -> erro(HttpStatus.NOT_FOUND, "serviço não existe");
        };
    }

    private static ResponseEntity<Map<String, Object>> erro(HttpStatus status, String mensagem) {
        return ResponseEntity.status(status).body(Map.of("erro", mensagem));
    }
}
