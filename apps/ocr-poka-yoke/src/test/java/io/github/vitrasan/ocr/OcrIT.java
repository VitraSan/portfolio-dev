package io.github.vitrasan.ocr;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.assertions.LocatorAssertions.HasTextOptions;
import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Tela, servidor e Tesseract de verdade. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class OcrIT {

    private static final HasTextOptions ATE_30_S = new HasTextOptions().setTimeout(30_000);

    private static Playwright playwright;
    private static Browser navegador;

    @LocalServerPort
    private int porta;

    private Page pagina;
    private final List<String> externos = new ArrayList<>();

    @BeforeAll
    static void abrir() {
        playwright = Playwright.create();
        navegador = playwright.chromium().launch();
    }

    @AfterAll
    static void fechar() {
        playwright.close();
    }

    @BeforeEach
    void novaPagina() {
        String origem = "http://localhost:" + porta;
        pagina = navegador.newPage();
        pagina.onRequest(r -> {
            if (!r.url().startsWith(origem) && !r.url().startsWith("blob:") && !r.url().startsWith("data:")) {
                externos.add(r.url());
            }
        });
        pagina.navigate(origem + "/");
    }

    @AfterEach
    void fecharPagina() {
        pagina.close();
    }

    private void clicar(String botao) {
        pagina.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(botao)).click();
    }

    @Test
    @DisplayName("amostra correta confere sem nenhuma requisição para fora")
    void amostraCorreta() {
        clicar("Gerar amostra");
        clicar("Ler e conferir");
        assertThat(pagina.locator("#veredito")).hasText("CONFERE", ATE_30_S);
        assertThat(pagina.locator("#resultado")).containsText("VIN esperado: válido");
        assertThat(externos).as("nenhuma requisição pode sair para a internet").isEmpty();
    }

    @Test
    @DisplayName("amostra com um caractere trocado não confere")
    void amostraErrada() {
        pagina.getByLabel("amostra com um caractere errado").check();
        clicar("Gerar amostra");
        clicar("Ler e conferir");
        assertThat(pagina.locator("#veredito")).hasText("NÃO CONFERE", ATE_30_S);
        // o caractere trocado tem de aparecer marcado; o OCR pode errar algum outro, então não fixamos o total
        assertThat(pagina.locator("#lido mark", new Page.LocatorOptions().setHasText("Y"))).hasCount(1);
    }
}
