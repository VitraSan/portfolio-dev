package io.github.vitrasan.rastreador.dados;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Mensagens recusadas. */
@Repository
public class Invalidos {

    public record Invalido(Instant recebidoEm, String motivo, String conteudo) { }

    private final JdbcClient banco;

    Invalidos(JdbcClient banco) {
        this.banco = banco;
    }

    public void gravar(int particao, long deslocamento, String motivo, String conteudo) {
        banco.sql("""
                insert into evento_invalido (particao, deslocamento, motivo, conteudo)
                values (?, ?, ?, ?) on conflict do nothing""")
                .params(particao, deslocamento, limpar(motivo, 300), limpar(conteudo, 2000)).update();
    }

    public List<Invalido> ultimos() {
        return banco.sql("select recebido_em, motivo, conteudo from evento_invalido order by recebido_em desc limit 50")
                .query((r, i) -> new Invalido(r.getTimestamp(1).toInstant(), r.getString(2), r.getString(3))).list();
    }

    /** O PostgreSQL não aceita o caractere nulo em texto, e aqui chega qualquer coisa. */
    private static String limpar(String texto, int maximo) {
        String limpo = texto == null ? "(vazio)" : texto.replace("\0", "");
        return limpo.length() <= maximo ? limpo : limpo.substring(0, maximo);
    }
}
