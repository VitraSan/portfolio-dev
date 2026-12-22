package io.github.vitrasan.rastreador;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static io.github.vitrasan.rastreador.dominio.Estacao.INSPECAO;
import static io.github.vitrasan.rastreador.dominio.Estacao.MONTAGEM_1;
import static io.github.vitrasan.rastreador.dominio.Estacao.PINTURA;
import static io.github.vitrasan.rastreador.dominio.Estacao.SOLDA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.ENTRADA;
import static io.github.vitrasan.rastreador.dominio.Evento.Tipo.SAIDA;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import io.github.vitrasan.rastreador.acesso.ContasIniciais;
import io.github.vitrasan.rastreador.dominio.Estacao;
import java.util.regex.Pattern;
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
    private BrowserContext sessao;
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
        sessao = navegador.newContext();
        pagina = sessao.newPage();
    }

    @AfterEach
    void fecharPagina() {
        sessao.close();
    }

    private void entrar(String login, String senha) {
        pagina.navigate("http://localhost:" + porta);
        assertThat(pagina).hasURL(Pattern.compile("/entrar\\.html$"));
        pagina.getByLabel("Login").fill(login);
        pagina.getByLabel("Senha").fill(senha);
        pagina.getByRole(AriaRole.BUTTON).click();
    }

    private void abrirPainel() {
        abrirPainel("lider");
    }

    private void abrirPainel(String login) {
        entrar(login, ContasIniciais.SENHA_DEMO);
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
        entrar("lider", ContasIniciais.SENHA_DEMO);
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

    private Locator botao(String nome) {
        return pagina.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(nome).setExact(true));
    }

    @Test
    @DisplayName("operador registra na própria estação, sem opção de outra, e o carro aparece no painel")
    void operadorRegistra() {
        abrirPainel("operador");
        assertThat(pagina.locator("#eu")).hasText("Olívia (demo) · Operador · Solda");
        assertThat(botao("Mensagens inválidas")).isHidden();
        assertThat(pagina.getByRole(AriaRole.LINK)).hasCount(0);
        botao("Registrar evento").click();
        assertThat(pagina.locator("#evento select[name=estacao] option")).hasText(new String[] {"Solda"});
        pagina.getByLabel("Carro").fill("0333");
        botao("Registrar").click();
        assertThat(pagina.locator("#evento .resultado")).hasText("Evento do carro 0333 registrado.");
        assertThat(carro(SOLDA, "0333")).isVisible();
    }

    @Test
    @DisplayName("senha errada mostra o erro e continua no login; sair fecha o acesso")
    void loginESaida() {
        entrar("lider", "senha-errada");
        assertThat(pagina.getByRole(AriaRole.ALERT)).containsText("Login ou senha incorretos");
        abrirPainel("lider");
        botao("Sair").click();
        assertThat(pagina).hasURL(Pattern.compile("/entrar\\.html$"));
        pagina.navigate("http://localhost:" + porta + "/index.html");
        assertThat(pagina).hasURL(Pattern.compile("/entrar\\.html$"));
    }

    @Test
    @DisplayName("administrador cria conta e desativa outra: o painel aberto dela volta para o login na hora")
    void administracao() {
        abrirPainel("operador");
        try (BrowserContext outra = navegador.newContext()) {
            Page operador = pagina;
            pagina = outra.newPage();
            abrirPainel("admin");
            assertThat(botao("Registrar evento")).isHidden();
            pagina.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Usuários")).click();

            pagina.locator("#nova [name=login]").fill("bia");
            pagina.locator("#nova [name=nome]").fill("<b>Bia</b>");
            pagina.locator("#nova [name=senha]").fill("uma senha comprida");
            botao("Criar conta").click();
            assertThat(pagina.locator("tr[data-login=bia]")).containsText("<b>Bia</b>");

            pagina.locator("tr[data-login=operador]").getByText("Desativar").click();
            assertThat(pagina.locator("tr[data-login=operador]")).containsText("Desativado");
            assertThat(pagina.locator("#auditoria tbody tr").first()).containsText("operador: OPERADOR em SOLDA, desativado");
            assertThat(operador).hasURL(Pattern.compile("/entrar\\.html$"));
        }
    }

    @Test
    @DisplayName("trocar a senha encerra a sessão, e só a nova entra")
    void trocaDeSenha() {
        abrirPainel("lider");
        botao("Trocar senha").click();
        pagina.getByLabel("Senha atual").fill(ContasIniciais.SENHA_DEMO);
        pagina.getByLabel("Nova senha").fill("outra senha comprida");
        botao("Trocar").click();
        assertThat(pagina).hasURL(Pattern.compile("/entrar\\.html$"));
        entrar("lider", ContasIniciais.SENHA_DEMO);
        assertThat(pagina.getByRole(AriaRole.ALERT)).containsText("incorretos");
        entrar("lider", "outra senha comprida");
        assertThat(pagina.locator("body")).hasAttribute("data-conexao", "ao-vivo");
    }
}
