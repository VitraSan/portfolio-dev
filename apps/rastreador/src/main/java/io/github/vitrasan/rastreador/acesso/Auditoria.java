package io.github.vitrasan.rastreador.acesso;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Quem fez o quê. Senha nunca entra aqui. */
@Repository
public class Auditoria {

    public enum Acao { ENTROU, SAIU, SENHA_ERRADA, BLOQUEADO, SENHA_TROCADA, USUARIO_CRIADO, USUARIO_ALTERADO, EVENTO_ENVIADO }

    public record Registro(Instant quando, String quem, Acao acao, String detalhe) { }

    private final JdbcClient banco;

    Auditoria(JdbcClient banco) {
        this.banco = banco;
    }

    public void registrar(String quem, Acao acao, String detalhe) {
        banco.sql("insert into auditoria (quem, acao, detalhe) values (?, ?, ?)").params(quem, acao.name(), detalhe).update();
    }

    public List<Registro> ultimos() {
        return banco.sql("select quando, quem, acao, detalhe from auditoria order by id desc limit 100")
                .query((r, i) -> new Registro(r.getTimestamp(1).toInstant(), r.getString(2), Acao.valueOf(r.getString(3)), r.getString(4)))
                .list();
    }
}
