package io.github.vitrasan.rastreador;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static io.github.vitrasan.rastreador.dominio.Estacao.INSPECAO;
import static io.github.vitrasan.rastreador.dominio.Estacao.MONTAGEM_1;
import static io.github.vitrasan.rastreador.dominio.Estacao.PINTURA;
import static io.github.vitrasan.rastreador.dominio.Estacao.SOLDA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.ENTRADA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.SAIDA;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import io.github.vitrasan.rastreador.dominio.Estacao;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** O painel num navegador de verdade, com os eventos passando pelo Kafka e pelo banco. */
class PainelIT extends BaseIT {

    private static Playwright playwright;
    private static Browser navegador;
    private Page pagina;

    @BeforeAll
    static void abrir() {
        playwright = Playwright.create();
        navegador = playwright.chromium().launch();
        PlaywrightAssertions.setDefaultAssertionTimeout(15_000);
    }

    @AfterAll
    static void fechar() {
        playwright.close();
    }

    @BeforeEach
    void novaPagina() {
        pagina = navegador.newPage();
    }

    @AfterEach
    void fecharPagina() {
        pagina.close();
    }

    private void abrirPainel() {
        pagina.navigate("http://localhost:" + porta);
        assertThat(pagina.locator("body")).hasAttribute("data-conexao", "ao-vivo");
    }

    private Locator posto(Estacao estacao) {
        return pagina.locator(".posto[data-estacao='%s']".formatted(estacao));
    }

    private Locator carro(Estacao estacao, String numero) {
        return posto(estacao).locator("[data-carro='%s']".formatted(numero));
    }

    @Test
    @DisplayName("o carro anda pela linha sem recarregar a página e sai ao ser concluído")
    void carroAnda() throws Exception {
        abrirPainel();
        assertThat(pagina.locator(".posto")).hasCount(6);
        publicar(evento("0142", SOLDA, ENTRADA, 40));
        assertThat(carro(SOLDA, "0142")).isVisible();

        publicar(evento("0142", SOLDA, SAIDA, 20), evento("0142", PINTURA, ENTRADA, 20));
        assertThat(carro(PINTURA, "0142")).isVisible();
        assertThat(carro(SOLDA, "0142")).hasCount(0);

        publicar(evento("0142", INSPECAO, ENTRADA, 5), evento("0142", INSPECAO, SAIDA, 0));
        assertThat(pagina.locator("[data-carro]")).hasCount(0);
        assertThat(pagina.locator("#concluidos")).hasText("1");
    }

    @Test
    @DisplayName("carro acima do limite aparece como atrasado e a estação vira gargalo")
    void atrasoEGargalo() throws Exception {
        abrirPainel();
        publicar(evento("0001", MONTAGEM_1, ENTRADA, 200), evento("0002", MONTAGEM_1, ENTRADA, 10));
        assertThat(carro(MONTAGEM_1, "0001")).hasAttribute("data-atrasado", "sim");
        assertThat(carro(MONTAGEM_1, "0002")).hasAttribute("data-atrasado", "nao");
        assertThat(posto(MONTAGEM_1).getByText("Gargalo")).isVisible();
        assertThat(posto(SOLDA).getByText("Gargalo")).isHidden();
        assertThat(pagina.locator("#atrasados")).hasText("1");
        assertThat(pagina.locator("#aviso")).containsText("Carro 0001 há 3min");
    }

    @Test
    @DisplayName("painel sem conexão avisa e, ao voltar, mostra o que aconteceu enquanto isso")
    void reconexao() throws Exception {
        pagina.route("**/api/linha/ao-vivo", Route::abort);
        pagina.navigate("http://localhost:" + porta);
        assertThat(pagina.locator("#conexao")).containsText("Sem conexão");

        publicar(evento("0007", PINTURA, ENTRADA, 5));
        esperarEventos("0007", 1);
        pagina.unroute("**/api/linha/ao-vivo");
        assertThat(pagina.locator("#conexao")).hasText("Ao vivo");
        assertThat(carro(PINTURA, "0007")).isVisible();
    }

    @Test
    @DisplayName("clicar no carro mostra o trajeto, com a saída presumida identificada")
    void trajeto() throws Exception {
        publicar(evento("0009", SOLDA, ENTRADA, 80), evento("0009", PINTURA, ENTRADA, 20));
        abrirPainel();
        carro(PINTURA, "0009").click();
        Locator linhas = pagina.getByRole(AriaRole.DIALOG).locator("tbody tr");
        assertThat(linhas).hasCount(2);
        assertThat(linhas.first()).containsText("(presumida)");
        assertThat(linhas.first()).containsText("1min00");
        assertThat(linhas.last()).containsText("na estação");
    }
}
