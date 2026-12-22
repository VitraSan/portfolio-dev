package io.github.vitrasan.rehash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.vitrasan.rehash.Hash.Formato;
import io.github.vitrasan.rehash.Hash.Parametros;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AutenticacaoTest {

    private static final ResultadoLogin ENTROU = new ResultadoLogin.Entrou(false, Optional.empty());
    private static final ResultadoLogin ENTROU_E_MIGROU = new ResultadoLogin.Entrou(true, Optional.empty());

    private final Map<String, String> banco = new HashMap<>();
    private final Autenticacao auth = new Autenticacao(new EmMemoria(banco));

    private record EmMemoria(Map<String, String> banco) implements RepositorioDeUsuarios {
        @Override
        public Optional<Usuario> buscar(String login) {
            return Optional.ofNullable(banco.get(login)).map(s -> new Usuario(login, s));
        }

        @Override
        public void gravarSenha(String login, String armazenado) {
            banco.put(login, armazenado);
        }
    }

    private static String md5(String s) {
        return HexFormat.of().formatHex(Hash.md5(s));
    }

    @Test
    @DisplayName("detecta o formato armazenado")
    void formatos() {
        assertThat(Hash.formatoDe("minhasenha")).isEqualTo(Formato.TEXTO);
        assertThat(Hash.formatoDe(md5("x"))).isEqualTo(Formato.MD5);
        assertThat(Hash.formatoDe(Hash.gerar("senha-forte-1"))).isEqualTo(Formato.SCRYPT);
    }

    @Test
    @DisplayName("senha em texto puro entra e é migrada no mesmo login")
    void textoPuro() {
        banco.put("ana", "senha-antiga-1");
        assertThat(auth.entrar("ana", "senha-antiga-1")).isEqualTo(ENTROU_E_MIGROU);
        assertThat(banco.get("ana")).startsWith("$scrypt$").doesNotContain("senha-antiga-1");
        assertThat(auth.entrar("ana", "senha-antiga-1")).as("segundo login já usa o hash").isEqualTo(ENTROU);
    }

    @Test
    @DisplayName("senha antiga e curta também é migrada, em vez de ficar em texto puro")
    void senhaCurta() {
        banco.put("leo", "1234");
        assertThat(auth.entrar("leo", "1234")).isEqualTo(ENTROU_E_MIGROU);
        assertThat(auth.entrar("leo", "1234")).isEqualTo(ENTROU);
    }

    @Test
    @DisplayName("senha em MD5 entra e é migrada")
    void senhaMd5() {
        banco.put("bia", md5("outra-senha-2"));
        assertThat(auth.entrar("bia", "outra-senha-2")).isEqualTo(ENTROU_E_MIGROU);
        assertThat(Hash.formatoDe(banco.get("bia"))).isEqualTo(Formato.SCRYPT);
    }

    @Test
    @DisplayName("senha errada não entra e não migra; usuário inexistente recebe a mesma resposta")
    void negado() {
        banco.put("caio", "texto-puro-3");
        assertThat(auth.entrar("caio", "errada")).isEqualTo(ResultadoLogin.NEGADO);
        assertThat(banco).containsEntry("caio", "texto-puro-3");
        assertThat(auth.entrar("ninguem", "x")).isEqualTo(ResultadoLogin.NEGADO);
        assertThat(auth.entrar("ninguem", "senha-ficticia-para-tempo")).isEqualTo(ResultadoLogin.NEGADO);
    }

    @Test
    @DisplayName("login aceita maiúscula e espaço em volta")
    void loginNormalizado() {
        banco.put("davi", "texto-puro-4");
        assertThat(auth.entrar("  DAVI ", "texto-puro-4")).isInstanceOf(ResultadoLogin.Entrou.class);
    }

    @Test
    @DisplayName("falha ao gravar o hash novo NÃO impede o login")
    void falhaNaMigracao() {
        banco.put("eva", "texto-puro-5");
        Autenticacao comBancoTravado = new Autenticacao(new RepositorioDeUsuarios() {
            @Override
            public Optional<Usuario> buscar(String login) {
                return new EmMemoria(banco).buscar(login);
            }

            @Override
            public void gravarSenha(String login, String armazenado) {
                throw new IllegalStateException("tabela bloqueada");
            }
        });
        assertThat(comBancoTravado.entrar("eva", "texto-puro-5"))
                .isEqualTo(new ResultadoLogin.Entrou(false, Optional.of("tabela bloqueada")));
    }

    @Test
    @DisplayName("hash com parâmetros antigos é regravado com os atuais")
    void parametrosAntigos() {
        banco.put("fabi", Hash.gerar("senha-forte-6", new Parametros(1 << 10, 8, 1)));
        assertThat(auth.entrar("fabi", "senha-forte-6")).isEqualTo(ENTROU_E_MIGROU);
        assertThat(banco.get("fabi")).contains("N=16384");
    }

    @Test
    @DisplayName("troca de senha grava hash, nunca texto puro")
    void trocaDeSenha() {
        banco.put("gil", "texto-puro-7");
        auth.trocarSenha("gil", "texto-puro-7", "nova-senha-forte");
        assertThat(Hash.formatoDe(banco.get("gil"))).isEqualTo(Formato.SCRYPT);
        assertThat(auth.entrar("gil", "nova-senha-forte")).isEqualTo(ENTROU);
        assertThatThrownBy(() -> auth.trocarSenha("gil", "nova-senha-forte", "curta")).hasMessageContaining("8 caracteres");
        assertThat(auth.trocarSenha("gil", "errada", "outra-senha-forte")).isEqualTo(ResultadoLogin.NEGADO);
    }

    @Test
    @DisplayName("sal aleatório: a mesma senha gera hashes diferentes")
    void salAleatorio() {
        assertThat(Hash.gerar("mesma-senha-8")).isNotEqualTo(Hash.gerar("mesma-senha-8"));
    }

    @Test
    @DisplayName("acento composto ou decomposto é a mesma senha")
    void unicode() {
        banco.put("ines", Hash.gerar("cora\u00e7\u00e3o-9"));
        assertThat(auth.entrar("ines", "corac\u0327a\u0303o-9")).isEqualTo(ENTROU);
    }

    @Test
    @DisplayName("toString do usuário não vaza a senha")
    void toStringSemSenha() {
        assertThat(new Usuario("ana", "segredo")).hasToString("Usuario[login=ana]");
    }
}
