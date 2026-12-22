package io.github.vitrasan.painel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Serviço de mentira para a demo e o E2E, num processo separado e só com o JDK.
 * GET /health responde 200; POST /quebrar derruba o processo; POST /lento?1000 deixa a saúde lenta.
 */
public final class ServicoFake {

    private ServicoFake() {
    }

    public static void main(String[] args) throws IOException {
        AtomicLong atrasoMs = new AtomicLong();
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", Integer.parseInt(args[0])), 0);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.createContext("/health", ex -> {
            dormir(atrasoMs.get());
            responder(ex);
        });
        http.createContext("/lento", ex -> {
            atrasoMs.set(Long.parseLong(ex.getRequestURI().getQuery()));
            responder(ex);
        });
        http.createContext("/quebrar", ex -> {
            responder(ex);
            Runtime.getRuntime().halt(1);
        });
        http.start();
        // Morre junto com quem o criou, para a demo não deixar processo órfão.
        ProcessHandle.current().parent().ifPresent(pai -> pai.onExit().thenRun(() -> System.exit(0)));
    }

    /** Comando que sobe o serviço, usado também como comando de restart. */
    static List<String> comando(int porta) {
        String java = ProcessHandle.current().info().command().orElse("java");
        String classes = ServicoFake.class.getProtectionDomain().getCodeSource().getLocation().getPath();
        return List.of(java, "-Xshare:auto", "-cp", new java.io.File(classes).getPath(),
                ServicoFake.class.getName(), String.valueOf(porta));
    }

    private static void responder(HttpExchange ex) throws IOException {
        ex.sendResponseHeaders(200, -1);
        ex.close();
    }

    private static void dormir(long ms) {
        try {
            TimeUnit.MILLISECONDS.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
