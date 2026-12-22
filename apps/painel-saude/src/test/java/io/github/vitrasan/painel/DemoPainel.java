package io.github.vitrasan.painel;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.SpringApplication;

/** Sobe dois serviços fake e o painel apontando para eles: <code>mvn spring-boot:test-run&#64;demo</code>. */
public final class DemoPainel {

    private DemoPainel() {
    }

    public static void main(String[] args) {
        ExecutorDeProcesso processos = new ExecutorDeProcesso();
        List<String> parametros = new ArrayList<>(List.of(args));
        parametros.add("--painel.intervalo=1s");
        parametros.add("--painel.espera-reinicio=3s");
        configurar(parametros, 0, "api-pedidos", "API de pedidos", 4101);
        configurar(parametros, 1, "api-etiquetas", "API de etiquetas", 4102);
        processos.executar(ServicoFake.comando(4101));
        processos.executar(ServicoFake.comando(4102));
        SpringApplication.run(PainelApplication.class, parametros.toArray(String[]::new));
    }

    static void configurar(List<String> parametros, int i, String id, String nome, int porta) {
        String s = "--painel.servicos[%d].".formatted(i);
        parametros.add(s + "id=" + id);
        parametros.add(s + "nome=" + nome);
        parametros.add(s + "url=http://127.0.0.1:%d/health".formatted(porta));
        parametros.add(s + "timeout=1500ms");
        parametros.add(s + "lento=800ms");
        List<String> comando = ServicoFake.comando(porta);
        for (int j = 0; j < comando.size(); j++) {
            parametros.add(s + "reiniciar[%d]=%s".formatted(j, comando.get(j)));
        }
    }
}
