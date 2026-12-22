package io.github.vitrasan.rastreador;

import org.springframework.boot.SpringApplication;

/** Painel com a linha simulada: {@code mvn -pl apps/rastreador spring-boot:test-run@demo}. Só precisa do Docker aberto. */
class DemoRastreador {

    public static void main(String[] args) {
        SpringApplication.from(RastreadorApplication::main).with(Conteineres.class)
                .run("--rastreador.simulador=true", "--rastreador.contas-demo=true",
                         "--rastreador.limite=15s", "--rastreador.janela=5m");
    }
}
