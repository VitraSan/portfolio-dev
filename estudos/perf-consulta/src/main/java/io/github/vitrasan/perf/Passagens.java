package io.github.vitrasan.perf;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Caso: tela de passagens por catraca. Para um dia, listar cada pessoa com a primeira entrada, a última
 * saída e o total de passagens. A versão original levava ~35 s. Aqui o caso é reproduzido com SQLite e
 * dados sintéticos para mostrar o porquê.
 */
public final class Passagens implements AutoCloseable {

    public record Linha(String pessoa, String secao, String primeira, String ultima, int passagens) { }

    private record Pessoa(int id, String nome, String secao) { }

    private static final List<String> SECOES = List.of("MONTAGEM", "PINTURA", "SOLDA", "LOGISTICA", "QUALIDADE", "ADM");
    private static final int PASSAGENS_POR_DIA = 4;
    private static final LocalDate PRIMEIRO_DIA = LocalDate.of(2026, 1, 1);

    static final String SQL_RAPIDA = """
            SELECT p.nome, p.secao, a.primeira, a.ultima, a.passagens
            FROM (
              SELECT pessoa_id, MIN(instante) AS primeira, MAX(instante) AS ultima, COUNT(*) AS passagens
              FROM passagens
              WHERE instante >= ? AND instante < ?
              GROUP BY pessoa_id
            ) a
            JOIN pessoas p ON p.id = a.pessoa_id
            ORDER BY p.nome
            """;

    static final String SQL_LENTA_POR_PESSOA = """
            SELECT
              (SELECT MIN(instante) FROM passagens WHERE pessoa_id = ?1 AND substr(instante, 1, 10) = ?2),
              (SELECT MAX(instante) FROM passagens WHERE pessoa_id = ?1 AND substr(instante, 1, 10) = ?2),
              (SELECT COUNT(*)      FROM passagens WHERE pessoa_id = ?1 AND substr(instante, 1, 10) = ?2)
            """;

    private final Connection db;

    public Passagens() throws SQLException {
        db = DriverManager.getConnection("jdbc:sqlite::memory:");
        executar("CREATE TABLE pessoas (id INTEGER PRIMARY KEY, nome TEXT NOT NULL, secao TEXT NOT NULL)");
        executar("""
                CREATE TABLE passagens (
                  id INTEGER PRIMARY KEY,
                  pessoa_id INTEGER NOT NULL REFERENCES pessoas(id),
                  instante TEXT NOT NULL,       -- 'YYYY-MM-DD HH:MM:SS'
                  catraca TEXT NOT NULL
                )""");
    }

    /** Gerador determinístico: mesma semente, mesmos dados, benchmark reproduzível. */
    public void popular(int pessoas, int dias) throws SQLException {
        Random aleatorio = new Random(42); // algoritmo fixado na especificação: igual em qualquer JVM
        db.setAutoCommit(false);
        try (PreparedStatement p = db.prepareStatement("INSERT INTO pessoas VALUES (?, ?, ?)");
                PreparedStatement g = db.prepareStatement("INSERT INTO passagens (pessoa_id, instante, catraca) VALUES (?, ?, ?)")) {
            for (int id = 1; id <= pessoas; id++) {
                inserir(p, id, "Pessoa %05d".formatted(id), SECOES.get(id % SECOES.size()));
            }
            for (int d = 0; d < dias; d++) {
                LocalDate dia = PRIMEIRO_DIA.plusDays(d);
                for (int id = 1; id <= pessoas; id++) {
                    if (aleatorio.nextInt(10) == 0) {
                        continue; // falta
                    }
                    for (int k = 0; k < PASSAGENS_POR_DIA; k++) {
                        int minuto = 360 + k * 600 / PASSAGENS_POR_DIA + aleatorio.nextInt(120);
                        LocalTime hora = LocalTime.ofSecondOfDay(minuto * 60L + aleatorio.nextInt(60));
                        inserir(g, id, "%s %tT".formatted(dia, hora), "CAT-" + (1 + aleatorio.nextInt(8)));
                    }
                }
            }
            db.commit();
        } finally {
            db.setAutoCommit(true);
        }
    }

    /**
     * Versão lenta, com os três problemas da original:
     * <ol>
     *   <li>N+1: uma consulta por pessoa, disparada pela aplicação;</li>
     *   <li>função sobre a coluna (substr) no WHERE, que impede o uso de índice;</li>
     *   <li>subconsultas separadas para primeira, última e contagem.</li>
     * </ol>
     */
    public List<Linha> lenta(LocalDate dia) throws SQLException {
        List<Pessoa> pessoas = new ArrayList<>();
        try (Statement st = db.createStatement();
                ResultSet rs = st.executeQuery("SELECT id, nome, secao FROM pessoas ORDER BY nome")) {
            while (rs.next()) {
                pessoas.add(new Pessoa(rs.getInt(1), rs.getString(2), rs.getString(3)));
            }
        }
        List<Linha> linhas = new ArrayList<>();
        try (PreparedStatement ps = db.prepareStatement(SQL_LENTA_POR_PESSOA)) {
            for (Pessoa p : pessoas) {
                ps.setInt(1, p.id());
                ps.setString(2, dia.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getString(1) != null) {
                        linhas.add(new Linha(p.nome(), p.secao(), rs.getString(1), rs.getString(2), rs.getInt(3)));
                    }
                }
            }
        }
        return linhas;
    }

    /** Versão rápida: uma consulta, intervalo [dia, dia+1) em vez de função na coluna, agregação única. */
    public List<Linha> rapida(LocalDate dia) throws SQLException {
        List<Linha> linhas = new ArrayList<>();
        try (PreparedStatement ps = db.prepareStatement(SQL_RAPIDA)) {
            ps.setString(1, dia.toString());
            ps.setString(2, dia.plusDays(1).toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    linhas.add(new Linha(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5)));
                }
            }
        }
        return linhas;
    }

    /** Índice composto que serve à consulta: filtra pelo intervalo do dia e já traz pessoa_id. */
    public void criarIndice() throws SQLException {
        executar("CREATE INDEX IF NOT EXISTS ix_passagens_instante_pessoa ON passagens (instante, pessoa_id)");
        executar("ANALYZE");
    }

    public int total() throws SQLException {
        try (Statement st = db.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM passagens")) {
            return rs.getInt(1);
        }
    }

    List<String> plano(String sql) throws SQLException {
        List<String> passos = new ArrayList<>();
        try (Statement st = db.createStatement(); ResultSet rs = st.executeQuery("EXPLAIN QUERY PLAN " + sql)) {
            while (rs.next()) {
                passos.add(rs.getString("detail"));
            }
        }
        return passos;
    }

    void executar(String sql) throws SQLException {
        try (Statement st = db.createStatement()) {
            st.execute(sql);
        }
    }

    @Override
    public void close() throws SQLException {
        db.close();
    }

    private static void inserir(PreparedStatement ps, Object... valores) throws SQLException {
        for (int i = 0; i < valores.length; i++) {
            ps.setObject(i + 1, valores[i]);
        }
        ps.executeUpdate();
    }
}
