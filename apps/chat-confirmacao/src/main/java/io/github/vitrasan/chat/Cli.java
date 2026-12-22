package io.github.vitrasan.chat;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.util.HashSet;
import java.util.Scanner;
import java.util.Set;

/** Precisa de credencial da API: {@code ant auth login} ou a variável ANTHROPIC_API_KEY. */
public final class Cli {

    private Cli() {
    }

    public static void main(String[] args) {
        Agente agente = new Agente(Modelo.daApi(AnthropicOkHttpClient.fromEnv()), new Almoxarifado(),
                System.getProperty("user.name"));
        System.out.println("Assistente do almoxarifado (dados fictícios). Linha vazia para sair.");
        Scanner teclado = new Scanner(System.in, System.console() == null ? java.nio.charset.Charset.defaultCharset()
                : System.console().charset());
        while (true) {
            System.out.print("\nvocê> ");
            String texto = teclado.hasNextLine() ? teclado.nextLine() : "";
            if (texto.isBlank()) {
                return;
            }
            Saida saida = agente.enviar(texto);
            while (saida instanceof Saida.Confirmar c) {
                saida = agente.decidir(perguntar(c, teclado));
            }
            System.out.println("\nassistente> " + switch (saida) {
                case Saida.Resposta r -> r.texto();
                case Saida.Recusado r -> r.texto();
                case Saida.Confirmar c -> throw new IllegalStateException("já tratado acima");
            });
        }
    }

    private static Set<String> perguntar(Saida.Confirmar pedido, Scanner teclado) {
        if (!pedido.texto().isEmpty()) {
            System.out.println("\nassistente> " + pedido.texto());
        }
        Set<String> confirmadas = new HashSet<>();
        for (Saida.AcaoPendente a : pedido.acoes()) {
            System.out.printf("  ! %s. Confirmar? [s/N] ", a.resumo());
            String r = teclado.hasNextLine() ? teclado.nextLine().strip() : "";
            if (r.equalsIgnoreCase("s") || r.equalsIgnoreCase("sim")) {
                confirmadas.add(a.id());
            }
        }
        return confirmadas;
    }
}
