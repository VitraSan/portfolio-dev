package io.github.vitrasan.painel;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.assertions.LocatorAssertions.HasAttributeOptions;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.RequestOptions;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** O painel de verdade, num navegador de verdade, vigiando dois processos de verdade. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PainelIT {

    private static final int PORTA_PEDIDOS = portaLivre();
    private static final int PORTA_ETIQUETAS = portaLivre();
    private static final HasAttributeOptions ATE_10_S = new HasAttributeOptions().setTimeout(10_000);

    private static Playwright playwright;
    private static Browser navegador;

    @LocalServerPort
    private int porta;

    private Page pagina;
    private APIRequestContext http;

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry r) {
        r.add("painel.intervalo", () -> "300ms");
        r.add("painel.espera-reinicio", () -> "3s");
        servico(r, 0, "api-pedidos", "API de pedidos", PORTA_PEDIDOS);
        servico(r, 1, "api-etiquetas", "API de etiquetas", PORTA_ETIQUETAS);
    }

    private static void servico(DynamicPropertyRegistry r, int i, String id, String nome, int porta) {
        String s = "painel.servicos[%d].".formatted(i);
        r.add(s + "id", () -> id);
        r.add(s + "nome", () -> nome);
        r.add(s + "url", () -> "http://127.0.0.1:%d/health".formatted(porta));
        r.add(s + "timeout", () -> "3s");
        r.add(s + "lento", () -> "800ms");
        List<String> comando = ServicoFake.comando(porta);
        for (int j = 0; j < comando.size(); j++) {
            String argumento = comando.get(j);
            r.add(s + "reiniciar[%d]".formatted(j), () -> argumento);
        }
    }

    private static int portaLivre() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @BeforeAll
    static void abrir() {
        ExecutorDeProcesso processos = new ExecutorDeProcesso();
        processos.executar(ServicoFake.comando(PORTA_PEDIDOS));
        processos.executar(ServicoFake.comando(PORTA_ETIQUETAS));
        playwright = Playwright.create();
        navegador = playwright.chromium().launch();
    }

    @AfterAll
    static void fechar() {
        playwright.close();
        ProcessHandle.current().children()
                .filter(p -> p.info().command().orElse("").contains("java"))
                .forEach(ProcessHandle::destroy);
    }

    @BeforeEach
    void novaPagina() {
        pagina = navegador.newPage();
        http = pagina.request();
        pagina.navigate(url("/"));
    }

    @AfterEach
    void fecharPagina() {
        pagina.close();
    }

    private String url(String caminho) {
        return "http://localhost:" + porta + caminho;
    }

    private Locator cartao(String id) {
        return pagina.locator(".servico[data-id='%s']".formatted(id));
    }

    private Locator botao(Locator dentro, String nome) {
        return dentro.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(nome));
    }

    @Test
    @DisplayName("serviço cai, painel dispara alarme, restart pelo painel traz de volta")
    void quedaERestart() {
        Locator pedidos = cartao("api-pedidos");
        Locator corpo = pagina.locator("body");
        assertThat(pedidos).hasAttribute("data-estado", "NO_AR", ATE_10_S);
        assertThat(corpo).hasAttribute("data-alarme", "nao");

        http.post("http://127.0.0.1:%d/quebrar".formatted(PORTA_PEDIDOS));

        assertThat(pedidos).hasAttribute("data-estado", "FORA", ATE_10_S);
        assertThat(corpo).hasAttribute("data-alarme", "sim");
        assertThat(pagina.locator("#resumo")).containsText("API de pedidos fora do ar");
        assertThat(pagina.locator("#silenciar")).isVisible();
        assertThat(cartao("api-etiquetas")).hasAttribute("data-estado", "NO_AR");

        // cancelar não reinicia
        botao(pedidos, "Reiniciar").click();
        botao(pagina.locator("#confirmar"), "Cancelar").click();
        assertThat(pagina.locator("#confirmar")).isHidden();
        assertThat(pedidos).hasAttribute("data-estado", "FORA");

        // confirmar reinicia
        botao(pedidos, "Reiniciar").click();
        pagina.locator("#confirmar-sim").click();
        assertThat(pedidos).hasAttribute("data-estado", Pattern.compile("REINICIANDO|NO_AR"));
        assertThat(pedidos).hasAttribute("data-estado", "NO_AR", ATE_10_S);
        assertThat(corpo).hasAttribute("data-alarme", "nao");
    }

    @Test
    @DisplayName("serviço lento aparece como LENTO sem disparar alarme")
    void lento() {
        assertThat(cartao("api-etiquetas")).hasAttribute("data-estado", "NO_AR", ATE_10_S);
        http.post("http://127.0.0.1:%d/lento?1000".formatted(PORTA_ETIQUETAS));
        try {
            assertThat(cartao("api-etiquetas")).hasAttribute("data-estado", "LENTO", ATE_10_S);
            assertThat(pagina.locator("body")).hasAttribute("data-alarme", "nao");
        } finally {
            http.post("http://127.0.0.1:%d/lento?0".formatted(PORTA_ETIQUETAS));
        }
    }

    @Test
    @DisplayName("API recusa restart sem o cabeçalho de confirmação e de serviço que não existe")
    void apiDeRestart() {
        assertThat(http.post(url("/api/servicos/api-pedidos/reiniciar")).status()).isEqualTo(428);
        assertThat(http.post(url("/api/servicos/outro/reiniciar"),
                RequestOptions.create().setHeader("x-confirmar", "sim")).status()).isEqualTo(404);
    }

    @Test
    @DisplayName("API não serve arquivos fora da pasta pública")
    void pathTraversal() {
        assertThat(http.get(url("/..%2Fapplication.yml")).status()).isIn(400, 404);
        assertThat(http.get(url("/application.yml")).status()).isEqualTo(404);
    }
}
