package io.github.vitrasan.rastreador.acesso;

import io.github.vitrasan.rastreador.RastreadorProperties;
import io.github.vitrasan.rastreador.acesso.Auditoria.Acao;
import io.github.vitrasan.rastreador.dominio.Estacao;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contas, senhas e tentativas de entrar. */
@Service
public class Usuarios implements UserDetailsService {

    static final int TENTATIVAS = 5;
    private static final int SENHA_MINIMA = 12;
    /** O bcrypt ignora o que passa disso. */
    private static final int SENHA_MAXIMA_BYTES = 72;
    private static final Pattern LOGIN = Pattern.compile("[a-z0-9.]{3,30}");

    public record Usuario(String login, String nome, Perfil perfil, Estacao estacao, boolean ativo) { }

    public record Novo(String login, String nome, String senha, Perfil perfil, Estacao estacao) { }

    public record Alteracao(Perfil perfil, Estacao estacao, boolean ativo) { }

    private final JdbcClient banco;
    private final PasswordEncoder senhas;
    private final Auditoria auditoria;
    private final RastreadorProperties config;
    private final Clock relogio;

    Usuarios(JdbcClient banco, PasswordEncoder senhas, Auditoria auditoria, RastreadorProperties config, Clock relogio) {
        this.banco = banco;
        this.senhas = senhas;
        this.auditoria = auditoria;
        this.config = config;
        this.relogio = relogio;
    }

    @Override
    public Conta loadUserByUsername(String digitado) {
        Instant agora = relogio.instant();
        return normalizar(digitado).flatMap(login -> banco.sql("select * from usuario where login = ?").param(login)
                .query((r, i) -> {
                    Timestamp bloqueio = r.getTimestamp("bloqueado_ate");
                    return new Conta(login, r.getString("senha"), r.getBoolean("ativo"),
                            bloqueio != null && bloqueio.toInstant().isAfter(agora), r.getString("nome"),
                            Perfil.valueOf(r.getString("perfil")), estacao(r.getString("estacao")), r.getInt("versao"));
                }).optional())
                .orElseThrow(() -> new UsernameNotFoundException("usuário não encontrado"));
    }

    /** Contas ativas e a versão atual de cada uma. */
    public Map<String, Integer> versoes() {
        return banco.sql("select login, versao from usuario where ativo")
                .query((r, i) -> Map.entry(r.getString(1), r.getInt(2))).list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    boolean continuaValendo(Conta conta) {
        return banco.sql("select count(*) from usuario where login = ? and versao = ? and ativo")
                .params(conta.getUsername(), conta.versao()).query(Integer.class).single() == 1;
    }

    public List<Usuario> todos() {
        return banco.sql("select login, nome, perfil, estacao, ativo from usuario order by login")
                .query((r, i) -> new Usuario(r.getString(1), r.getString(2), Perfil.valueOf(r.getString(3)),
                        estacao(r.getString(4)), r.getBoolean(5))).list();
    }

    @Transactional
    public void criar(String quem, Novo n) {
        if (n.login() == null || !LOGIN.matcher(n.login()).matches()) {
            throw new AcessoInvalido("O login deve ter de 3 a 30 letras minúsculas sem acento, números ou ponto.");
        }
        if (n.nome() == null || n.nome().isBlank() || n.nome().length() > 80 || n.nome().indexOf('\0') >= 0) {
            throw new AcessoInvalido("O nome deve ter de 1 a 80 caracteres.");
        }
        conferirPerfil(n.perfil(), n.estacao());
        conferirSenha(n.senha());
        int criados = banco.sql("""
                insert into usuario (login, nome, senha, perfil, estacao) values (?, ?, ?, ?, ?)
                on conflict do nothing""")
                .params(n.login(), n.nome().strip(), senhas.encode(n.senha()), n.perfil().name(), texto(n.estacao())).update();
        if (criados == 0) {
            throw new AcessoInvalido("Já existe um usuário com esse login.");
        }
        auditoria.registrar(quem, Acao.USUARIO_CRIADO, n.login() + ": " + descrever(n.perfil(), n.estacao()));
    }

    /** @return falso se o usuário não existe */
    @Transactional
    public boolean alterar(String quem, String login, Alteracao a) {
        conferirPerfil(a.perfil(), a.estacao());
        if (quem.equals(login)) {
            throw new AcessoInvalido("Ninguém altera o próprio acesso. Peça a outro administrador.");
        }
        // A trava põe em fila os administradores que mexem em contas ao mesmo tempo. Sem ela, dois que se
        // desativassem no mesmo instante deixariam o sistema sem nenhum.
        List<String> administradores = banco
                .sql("select login from usuario where perfil = 'ADMIN' and ativo order by login for update")
                .query(String.class).list();
        if (!administradores.contains(quem)) {
            throw new AcessoInvalido("O seu acesso de administrador acabou de ser retirado.");
        }
        int alterados = banco.sql("""
                update usuario set perfil = ?, estacao = ?, ativo = ?, versao = versao + 1, falhas = 0, bloqueado_ate = null
                where login = ?""").params(a.perfil().name(), texto(a.estacao()), a.ativo(), login).update();
        if (alterados == 0) {
            return false;
        }
        auditoria.registrar(quem, Acao.USUARIO_ALTERADO,
                login + ": " + descrever(a.perfil(), a.estacao()) + (a.ativo() ? "" : ", desativado"));
        return true;
    }

    /** Também encerra as sessões abertas, inclusive a de quem trocou. */
    @Transactional
    public void trocarSenha(String login, String nova) {
        conferirSenha(nova);
        banco.sql("update usuario set senha = ?, versao = versao + 1 where login = ?").params(senhas.encode(nova), login).update();
        auditoria.registrar(login, Acao.SENHA_TROCADA, "");
    }

    /**
     * Conta o erro e bloqueia na quinta vez seguida. É uma instrução só para tentativas simultâneas não se perderem.
     * Durante o bloqueio não conta, senão bastaria insistir para manter alguém de fora para sempre.
     */
    @Transactional
    void senhaErrada(String digitado) {
        Instant agora = relogio.instant();
        Optional<Boolean> bloqueou = normalizar(digitado).flatMap(login -> banco.sql("""
                update usuario set falhas = case when falhas + 1 >= :limite then 0 else falhas + 1 end,
                                   bloqueado_ate = case when falhas + 1 >= :limite then :ate end
                where login = :login and (bloqueado_ate is null or bloqueado_ate <= :agora)
                returning bloqueado_ate is not null""")
                .param("limite", TENTATIVAS).param("login", login)
                .param("ate", agora.plus(config.bloqueio()).atOffset(ZoneOffset.UTC))
                .param("agora", agora.atOffset(ZoneOffset.UTC))
                .query(Boolean.class).optional());
        // O texto digitado não vai para a auditoria: é comum alguém escrever a senha no campo do login.
        bloqueou.ifPresent(b -> auditoria.registrar(normalizar(digitado).orElseThrow(),
                b ? Acao.BLOQUEADO : Acao.SENHA_ERRADA, ""));
    }

    void senhaCerta(String login) {
        banco.sql("update usuario set falhas = 0, bloqueado_ate = null where login = ? and falhas > 0").param(login).update();
    }

    boolean vazio() {
        return banco.sql("select count(*) from usuario").query(Integer.class).single() == 0;
    }

    private static Optional<String> normalizar(String digitado) {
        return Optional.ofNullable(digitado).map(t -> t.strip().toLowerCase(Locale.ROOT)).filter(t -> LOGIN.matcher(t).matches());
    }

    private static void conferirPerfil(Perfil perfil, Estacao estacao) {
        if (perfil == null) {
            throw new AcessoInvalido("Escolha o perfil.");
        }
        if ((perfil == Perfil.OPERADOR) != (estacao != null)) {
            throw new AcessoInvalido("Operador precisa de uma estação; os outros perfis não têm.");
        }
    }

    private static void conferirSenha(String senha) {
        if (senha == null || senha.length() < SENHA_MINIMA || senha.getBytes(StandardCharsets.UTF_8).length > SENHA_MAXIMA_BYTES) {
            throw new AcessoInvalido("A senha deve ter pelo menos %d caracteres e no máximo %d bytes."
                    .formatted(SENHA_MINIMA, SENHA_MAXIMA_BYTES));
        }
    }

    private static String descrever(Perfil perfil, Estacao estacao) {
        return estacao == null ? perfil.name() : perfil + " em " + estacao;
    }

    private static Estacao estacao(String nome) {
        return nome == null ? null : Estacao.valueOf(nome);
    }

    private static String texto(Estacao estacao) {
        return estacao == null ? null : estacao.name();
    }
}
