package io.github.vitrasan.sequencia;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Lote separado antes de imprimir, para a prévia mostrar o que vai e o que não vai. */
public record Lote(List<Etiqueta> validas, List<Rejeicao> rejeitadas) {

    public record Rejeicao(Etiqueta etiqueta, String motivo) { }

    public static Lote preparar(List<Etiqueta> etiquetas) {
        List<Etiqueta> validas = new ArrayList<>();
        List<Rejeicao> rejeitadas = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (Etiqueta e : etiquetas) {
            Optional<String> motivo = e.problema();
            if (motivo.isEmpty() && !vistos.add(e.barcode())) {
                motivo = Optional.of("barcode repetido no lote");
            }
            motivo.ifPresentOrElse(m -> rejeitadas.add(new Rejeicao(e, m)), () -> validas.add(e));
        }
        return new Lote(List.copyOf(validas), List.copyOf(rejeitadas));
    }
}
