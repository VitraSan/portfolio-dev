package io.github.vitrasan.sequencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EtiquetaTest {

    private static long contar(String regex, String texto) {
        return Pattern.compile(regex).matcher(texto).results().count();
    }

    @Test
    @DisplayName("tabela Code 128: todo padrão soma 11 módulos (stop soma 13)")
    void tabela() {
        assertThat(Code128.PADROES).hasSize(107).doesNotHaveDuplicates();
        assertThat(IntStream.range(0, 107)).allSatisfy(i ->
                assertThat(Code128.PADROES.get(i).chars().map(Character::getNumericValue).sum())
                        .as("padrão %d", i).isEqualTo(i == 106 ? 13 : 11));
    }

    @Test
    @DisplayName("Code 128 B: start, dados, checksum e stop")
    void code128() {
        // Exemplo clássico "PJJ123C": soma ponderada 879, 879 % 103 = 55
        assertThat(Code128.valores("PJJ123C")).containsExactly(104, 48, 42, 42, 17, 18, 19, 35, 55, 106);
        assertThat(Code128.larguras("ABC").stream().mapToInt(Integer::intValue).sum()).isEqualTo(11 * 5 + 13);
        assertThatThrownBy(() -> Code128.valores("ção")).hasMessageContaining("não suportado");
    }

    @ParameterizedTest(name = "[{0}] → {1}")
    @DisplayName("validação barra barcode vazio, zerado e fora do ASCII")
    @CsvSource(ignoreLeadingAndTrailingWhitespace = false, value = {
        "'',barcode vazio", "'   ',barcode vazio", "0,barcode zerado", "0000,barcode zerado",
        "çç,barcode com caractere fora do ASCII imprimível", "1000,",
    })
    void valida(String barcode, String motivo) {
        assertThat(new Etiqueta("X", barcode).problema().orElse(null)).isEqualTo(motivo);
    }

    @Test
    @DisplayName("lote separa válidas de rejeitadas, inclusive repetidas")
    void lote() {
        Lote lote = Lote.preparar(List.of(new Etiqueta("A", "123"), new Etiqueta("B", "0"), new Etiqueta("C", " 123 ")));
        assertThat(lote.validas()).extracting(Etiqueta::titulo).containsExactly("A");
        assertThat(lote.rejeitadas()).extracting(Lote.Rejeicao::motivo)
                .containsExactly("barcode zerado", "barcode repetido no lote");
    }

    @Test
    @DisplayName("ZPL escapa ^, ~ e acentos para não injetar comandos")
    void escape() {
        assertThat(Zpl.campo("A^XZ~B")).isEqualTo("^FH^FDA_5EXZ_7EB^FS");
        assertThat(Zpl.campo("Sequência")).isEqualTo("^FH^FDSequ_C3_AAncia^FS");
        String zpl = Zpl.gerar(new Etiqueta("Peça^XZ", "ABC123"));
        assertThat(zpl).startsWith("^XA");
        assertThat(contar("\\^XZ", zpl)).as("só pode haver um fim de etiqueta").isEqualTo(1);
    }

    @Test
    @DisplayName("etiqueta FALTANTE sai em destaque e com barcode próprio")
    void faltante() {
        assertThat(Zpl.gerar(Etiqueta.faltante(42)))
                .contains("^GB812,90,90", "^FR^FH^FDFALTANTE 0042", "^BCN,110,Y,N,N^FH^FDF0042");
    }

    @Test
    @DisplayName("prévia SVG tem uma barra por elemento preto do código")
    void previa() {
        String svg = PreviaSvg.gerar(new Etiqueta("Teste <1>", "AB"));
        long barrasEsperadas = (Code128.larguras("AB").size() + 1) / 2;
        assertThat(contar("<rect x=\"\\d+\" y=\"240\"", svg)).isEqualTo(barrasEsperadas);
        assertThat(svg).contains("Teste &lt;1&gt;");
        assertThatThrownBy(() -> PreviaSvg.gerar(new Etiqueta("X", "0"))).hasMessage("barcode zerado");
    }
}
