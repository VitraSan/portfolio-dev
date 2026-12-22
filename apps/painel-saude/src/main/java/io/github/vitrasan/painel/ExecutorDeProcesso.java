package io.github.vitrasan.painel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.stereotype.Component;

/** Lista de argumentos, sem shell: nada na configuração é interpretado como comando composto. */
@Component
class ExecutorDeProcesso implements Executor {

    @Override
    public void executar(List<String> comando) {
        try {
            new ProcessBuilder(comando)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
