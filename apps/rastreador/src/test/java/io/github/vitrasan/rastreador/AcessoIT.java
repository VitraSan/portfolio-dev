package io.github.vitrasan.rastreador;

import static io.github.vitrasan.rastreador.acesso.ContasIniciais.SENHA_DEMO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.vitrasan.rastreador.acesso.AcessoInvalido;
import io.github.vitrasan.rastreador.acesso.Perfil;
import io.github.vitrasan.rastreador.acesso.Usuarios;
import io.github.vitrasan.rastreador.acesso.Usuarios.Alteracao;
import io.github.vitrasan.rastreador.acesso.Usuarios.Novo;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Quem entra, o que cada perfil pode fazer e o que acontece quando o acesso muda. */
class AcessoIT extends BaseIT {

    private static final int SEM_LOGIN = 401;
    private static final int NEGADO = 403;
    private static final String EVENTO = "{\"carro\":\"M1\",\"estacao\":\"SOLDA\",\"tipo\":\"ENTRADA\"}";
    private static final String NOVA_CONTA = """
            {"login":"nova","nome":"Nova","senha":"uma senha comprida","perfil":"LIDER"}""";

    /** Resposta esperada para operador, líder e admin. Sem login é sempre 401. */
    record Rota(String metodo, String modelo, String caminho, String corpo, int operador, int lider, int admin) {
        @Override
        public String toString() {
            return metodo + " " + modelo;
        }
    }

    @Autowired
    private Usuarios usuarios;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rotasDaAplicacao;

    static Stream<Rota> matriz() {
        return Stream.of(
                new Rota("GET", "/api/eu", "/api/eu", null, 200, 200, 200),
                new Rota("POST", "/api/eu/senha", "/api/eu/senha",
                        "{\"atual\":\"demonstracao\",\"nova\":\"outra senha comprida\"}", 204, 204, 204),
                new Rota("GET", "/api/linha", "/api/linha", null, 200, 200, 200),
                new Rota("GET", "/api/linha/ao-vivo", "/api/linha/ao-vivo", null, 200, 200, 200),
                new Rota("GET", "/api/carros/{numero}", "/api/carros/X", null, 404, 404, 404),
                new Rota("POST", "/api/eventos", "/api/eventos", EVENTO, 202, 202, NEGADO),
                new Rota("GET", "/api/invalidos", "/api/invalidos", null, NEGADO, 200, 200),
                new Rota("GET", "/api/usuarios", "/api/usuarios", null, NEGADO, NEGADO, 200),
                new Rota("POST", "/api/usuarios", "/api/usuarios", NOVA_CONTA, NEGADO, NEGADO, 201),
                new Rota("PUT", "/api/usuarios/{login}", "/api/usuarios/lider",
                        "{\"perfil\":\"LIDER\",\"ativo\":true}", NEGADO, NEGADO, 204),
                new Rota("GET", "/api/auditoria", "/api/auditoria", null, NEGADO, NEGADO, 200));
    }

    private HttpRequest.Builder pedido(String metodo, String caminho, String corpo) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .header("content-type", "application/json")
                .method(metodo, corpo == null ? BodyPublishers.noBody() : BodyPublishers.ofString(corpo));
    }

    /** Só o status: a transmissão ao vivo nunca termina, então não dá para esperar o corpo. */
    private int status(HttpRequest pedido) throws Exception {
        HttpResponse<java.io.InputStream> r = HttpClient.newHttpClient().send(pedido, BodyHandlers.ofInputStream());
        r.body().close();
        return r.statusCode();
    }

    private int comSenha(String login, String senha, String metodo, String caminho, String corpo) throws Exception {
        return status(pedido(metodo, caminho, corpo).header("authorization", basic(login, senha)).build());
    }

    private List<String> auditoria() {
        return banco.queryForList("select quem || ' ' || acao || ' ' || detalhe from auditoria where quem <> 'sistema' order by id",
                String.class).stream().map(String::strip).toList();
    }

    /** Navegador mínimo: guarda os cookies e devolve o token contra CSRF. */
    private class Navegador {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpRequest.Builder comToken(HttpRequest.Builder p) {
            return p.header("x-xsrf-token", cookies.getCookieStore().getCookies().stream()
                    .filter(c -> c.getName().equals("XSRF-TOKEN")).map(HttpCookie::getValue).findFirst().orElse("nenhum"));
        }

        int enviar(HttpRequest.Builder p) throws Exception {
            return http.send(p.build(), BodyHandlers.discarding()).statusCode();
        }

        int get(String caminho) throws Exception {
            return enviar(pedido("GET", caminho, null));
        }

        String sessao() {
            return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID"))
                    .map(HttpCookie::getValue).findFirst().orElse("");
        }

        int entrar(String login, String senha) throws Exception {
            get("/entrar.html");
            return enviar(comToken(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/entrar"))
                    .header("content-type", "application/x-www-form-urlencoded")
                    .POST(BodyPublishers.ofString("username=" + login + "&password=" + senha))));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("matriz")
    @DisplayName("matriz de permissões: cada rota com cada perfil")
    void matrizDePermissoes(Rota r) throws Exception {
        assertThat(status(pedido(r.metodo(), r.caminho(), r.corpo()).header("authorization", basic("x", "y")).build()))
                .as("senha errada").isEqualTo(SEM_LOGIN);
        Map<String, Integer> esperado = Map.of("operador", r.operador(), "lider", r.lider(), "admin", r.admin());
        for (var e : esperado.entrySet()) {
            assertThat(comSenha(e.getKey(), SENHA_DEMO, r.metodo(), r.caminho(), r.corpo())).as(e.getKey()).isEqualTo(e.getValue());
        }
        Navegador anonimo = new Navegador();
        anonimo.get("/entrar.html");
        assertThat(anonimo.enviar(anonimo.comToken(pedido(r.metodo(), r.caminho(), r.corpo())))).as("sem login").isEqualTo(SEM_LOGIN);
    }

    @Test
    @DisplayName("toda rota da API está na matriz: criar uma rota sem decidir quem usa quebra o build")
    void matrizCompleta() {
        Set<String> existentes = rotasDaAplicacao.getHandlerMethods().keySet().stream()
                .flatMap(i -> i.getPatternValues().stream().filter(p -> p.startsWith("/api"))
                        .flatMap(p -> i.getMethodsCondition().getMethods().stream().map(m -> m + " " + p)))
                .collect(Collectors.toSet());
        assertThat(matriz().map(Rota::toString)).containsExactlyInAnyOrderElementsOf(existentes);
    }

    @Test
    @DisplayName("rota que ninguém liberou é negada até para o administrador")
    void negadoPorPadrao() throws Exception {
        assertThat(comSenha("admin", SENHA_DEMO, "GET", "/api/rota-nova", null)).isEqualTo(NEGADO);
        assertThat(comSenha("admin", SENHA_DEMO, "DELETE", "/api/usuarios/lider", null)).isEqualTo(NEGADO);
    }

    @Test
    @DisplayName("operador não registra em outra estação; o que registra fica com o nome dele")
    void propriaEstacao() throws Exception {
        String pintura = EVENTO.replace("SOLDA", "PINTURA");
        assertThat(comSenha("operador", SENHA_DEMO, "POST", "/api/eventos", pintura)).isEqualTo(NEGADO);
        assertThat(comSenha("lider", SENHA_DEMO, "POST", "/api/eventos", pintura)).isEqualTo(202);
        assertThat(comSenha("operador", SENHA_DEMO, "POST", "/api/eventos", EVENTO)).isEqualTo(202);
        assertThat(auditoria()).containsExactly("lider EVENTO_ENVIADO carro M1: ENTRADA em PINTURA",
                "operador EVENTO_ENVIADO carro M1: ENTRADA em SOLDA");
    }

    @Test
    @DisplayName("na quinta senha errada bloqueia até a senha certa; passado o prazo, entra")
    void bloqueio() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertThat(comSenha("lider", "errada", "GET", "/api/eu", null)).isEqualTo(SEM_LOGIN);
        }
        assertThat(comSenha("lider", SENHA_DEMO, "GET", "/api/eu", null)).as("4 erros ainda não bloqueiam").isEqualTo(200);
        for (int i = 0; i < 5; i++) {
            comSenha("LIDER", "errada", "GET", "/api/eu", null); // maiúscula não abre outra contagem
        }
        assertThat(comSenha("lider", SENHA_DEMO, "GET", "/api/eu", null)).as("bloqueado").isEqualTo(SEM_LOGIN);
        assertThat(comSenha("operador", SENHA_DEMO, "GET", "/api/eu", null)).as("os outros seguem").isEqualTo(200);
        assertThat(auditoria()).hasSize(9).last().isEqualTo("lider BLOQUEADO");
        await().atMost(Duration.ofSeconds(10)).until(() -> comSenha("lider", SENHA_DEMO, "GET", "/api/eu", null) == 200);
    }

    @Test
    @DisplayName("erros simultâneos são todos contados")
    void errosSimultaneos() {
        CompletableFuture.allOf(IntStream.range(0, 5).mapToObj(i -> CompletableFuture.runAsync(() -> {
            try {
                comSenha("lider", "errada", "GET", "/api/eu", null);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toArray(CompletableFuture[]::new)).join();
        assertThat(auditoria()).hasSize(5).last().isEqualTo("lider BLOQUEADO");
    }

    @Test
    @DisplayName("senha digitada no campo do login não vai parar na auditoria")
    void senhaNoLogin() throws Exception {
        assertThat(new Navegador().entrar("minhasenhasecreta", "x")).isEqualTo(SEM_LOGIN);
        assertThat(new Navegador().entrar("a%00b", "x")).isEqualTo(SEM_LOGIN);
        assertThat(auditoria()).isEmpty();
    }

    @Test
    @DisplayName("pelo navegador: sem o token contra CSRF é negado, com ele passa; entrar troca o id da sessão")
    void navegador() throws Exception {
        Navegador n = new Navegador();
        assertThat(n.entrar("lider", SENHA_DEMO)).isEqualTo(204);
        String antes = n.sessao();
        assertThat(n.get("/api/eu")).isEqualTo(200);
        assertThat(n.enviar(pedido("POST", "/api/eventos", EVENTO))).isEqualTo(NEGADO);
        assertThat(n.enviar(n.comToken(pedido("POST", "/api/eventos", EVENTO)))).isEqualTo(202);

        assertThat(n.entrar("lider", SENHA_DEMO)).isEqualTo(204);
        assertThat(n.sessao()).isNotEmpty().isNotEqualTo(antes);
        n.get("/api/eu");
        assertThat(n.enviar(n.comToken(pedido("POST", "/api/sair", null)))).isEqualTo(204);
        assertThat(n.get("/api/eu")).isEqualTo(SEM_LOGIN);
        assertThat(auditoria()).containsExactly("lider ENTROU", "lider EVENTO_ENVIADO carro M1: ENTRADA em SOLDA",
                "lider ENTROU", "lider SAIU");
    }

    @Test
    @DisplayName("mudar o acesso derruba a sessão aberta e a transmissão ao vivo")
    void acessoRetirado() throws Exception {
        Navegador n = new Navegador();
        n.entrar("lider", SENHA_DEMO);
        var aoVivo = n.http.send(pedido("GET", "/api/linha/ao-vivo", null).build(), BodyHandlers.ofInputStream());
        CompletableFuture<Void> fim = CompletableFuture.runAsync(() ->
                new BufferedReader(new InputStreamReader(aoVivo.body())).lines().forEach(l -> { }));
        assertThat(n.get("/api/invalidos")).isEqualTo(200);
        assertThat(fim).isNotDone();

        assertThat(comSenha("admin", SENHA_DEMO, "PUT", "/api/usuarios/lider", "{\"perfil\":\"LIDER\",\"ativo\":false}")).isEqualTo(204);
        assertThat(n.get("/api/invalidos")).isEqualTo(SEM_LOGIN);
        assertThat(fim).succeedsWithin(Duration.ofSeconds(5));
        assertThat(comSenha("lider", SENHA_DEMO, "GET", "/api/eu", null)).isEqualTo(SEM_LOGIN);
    }

    @Test
    @DisplayName("dois administradores que se desativam ao mesmo tempo: um deles continua")
    void sempreSobraUmAdministrador() {
        for (int rodada = 0; rodada < 10; rodada++) {
            limpar();
            usuarios.criar("sistema", new Novo("admin2", "Outro", SENHA_DEMO, Perfil.ADMIN, null));
            CountDownLatch largada = new CountDownLatch(1);
            CompletableFuture<?>[] dois = Stream.of(List.of("admin", "admin2"), List.of("admin2", "admin"))
                    .map(p -> CompletableFuture.runAsync(() -> {
                        try {
                            largada.await();
                            usuarios.alterar(p.get(0), p.get(1), new Alteracao(Perfil.ADMIN, null, false));
                        } catch (AcessoInvalido | InterruptedException e) {
                            // o segundo da fila é recusado
                        }
                    })).toArray(CompletableFuture[]::new);
            largada.countDown();
            CompletableFuture.allOf(dois).join();
            assertThat(usuarios.versoes()).containsAnyOf(Map.entry("admin", 1), Map.entry("admin2", 1));
        }
    }

    @Test
    @DisplayName("contas inválidas são recusadas com o motivo; a própria conta e a inexistente também")
    void contasInvalidas() throws Exception {
        for (String corpo : List.of(
                NOVA_CONTA.replace("\"nova\"", "\"Nova Conta\""),
                NOVA_CONTA.replace("\"nova\"", "\"admin\""),
                NOVA_CONTA.replace("uma senha comprida", "curta"),
                NOVA_CONTA.replace("uma senha comprida", "ç".repeat(37)),
                NOVA_CONTA.replace("LIDER", "OPERADOR"),
                NOVA_CONTA.replace("LIDER", "DONO"),
                "{}")) {
            assertThat(comSenha("admin", SENHA_DEMO, "POST", "/api/usuarios", corpo)).as(corpo).isEqualTo(400);
        }
        String acesso = "{\"perfil\":\"ADMIN\",\"ativo\":true}";
        assertThat(comSenha("admin", SENHA_DEMO, "PUT", "/api/usuarios/admin", acesso)).isEqualTo(400);
        assertThat(comSenha("admin", SENHA_DEMO, "PUT", "/api/usuarios/ninguem", acesso)).isEqualTo(404);
        assertThat(auditoria()).isEmpty();
    }

    @Test
    @DisplayName("senhas no banco só como hash, diferentes mesmo quando a senha é igual")
    void hash() {
        assertThat(banco.queryForList("select senha from usuario", String.class))
                .hasSize(3).doesNotHaveDuplicates().allMatch(s -> s.startsWith("{bcrypt}"));
    }
}
