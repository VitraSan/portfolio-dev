package io.github.vitrasan.perf;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PassagensTest {

    private static final LocalDate DIA_1 = LocalDate.of(2026, 1, 1);

    private Passagens passagens;

    @BeforeEach
    void abrir() throws SQLException {
        passagens = new Passagens();
    }

    @AfterEach
    void fechar() throws SQLException {
        passagens.close();
    }

    @Test
    @DisplayName("reescrita devolve exatamente o mesmo resultado da versão lenta")
    void mesmoResultado() throws SQLException {
        passagens.popular(120, 3);
        for (int d = 0; d < 4; d++) { // o 4º dia não tem passagem nenhuma
            LocalDate dia = DIA_1.plusDays(d);
            assertThat(passagens.rapida(dia)).as(dia.toString()).isEqualTo(passagens.lenta(dia)).hasSizeGreaterThan(d < 3 ? 90 : -1);
        }
        passagens.criarIndice();
        assertThat(passagens.rapida(DIA_1)).isEqualTo(passagens.lenta(DIA_1));
    }

    @Test
    @DisplayName("dia sem passagens devolve lista vazia nas duas versões")
    void diaVazio() throws SQLException {
        passagens.popular(10, 1);
        LocalDate longe = LocalDate.of(2030, 1, 1);
        assertThat(passagens.lenta(longe)).isEmpty();
        assertThat(passagens.rapida(longe)).isEmpty();
    }

    @Test
    @DisplayName("passagem às 23:59:59 entra no dia e 00:00:00 do dia seguinte não entra")
    void limiteDoDia() throws SQLException {
        passagens.executar("INSERT INTO pessoas VALUES (1, 'Teste', 'X')");
        passagens.executar("""
                INSERT INTO passagens (pessoa_id, instante, catraca)
                VALUES (1, '2026-01-01 00:00:00', 'A'), (1, '2026-01-01 23:59:59', 'A'), (1, '2026-01-02 00:00:00', 'A')""");
        assertThat(passagens.rapida(DIA_1))
                .containsExactly(new Passagens.Linha("Teste", "X", "2026-01-01 00:00:00", "2026-01-01 23:59:59", 2));
    }

    @Test
    @DisplayName("com índice, o plano usa busca por intervalo e não varredura da tabela")
    void plano() throws SQLException {
        passagens.popular(50, 2);
        passagens.criarIndice();
        String intervalo = "SELECT COUNT(*) FROM passagens WHERE instante >= '2026-01-01' AND instante < '2026-01-02'";
        String funcao = "SELECT COUNT(*) FROM passagens WHERE pessoa_id = 1 AND substr(instante, 1, 10) = '2026-01-01'";
        assertThat(passagens.plano(intervalo)).singleElement().asString()
                .startsWith("SEARCH").contains("ix_passagens_instante_pessoa");
        assertThat(passagens.plano(funcao)).as("substr na coluna não pode buscar pelo índice")
                .noneMatch(p -> p.startsWith("SEARCH"));
    }

    @Test
    @DisplayName("versão rápida é ao menos 10× mais rápida num volume médio")
    void ganho() throws SQLException {
        passagens.popular(800, 10);
        LocalDate dia = DIA_1.plusDays(4);
        long t0 = System.nanoTime();
        passagens.lenta(dia);
        long lenta = System.nanoTime() - t0;
        passagens.criarIndice();
        long t1 = System.nanoTime();
        passagens.rapida(dia);
        long rapida = System.nanoTime() - t1;
        assertThat((double) lenta / rapida).as("lenta %d ms, rápida %d ms", lenta / 1_000_000, rapida / 1_000_000)
                .isGreaterThanOrEqualTo(10);
    }
}
