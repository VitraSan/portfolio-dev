package io.github.vitrasan.ocr;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConferenciaTest {

    private static final String VIN = "1M8GDM9AXKP042788";

    @Test
    @DisplayName("limpar tira espaço, hífen, acento e deixa maiúsculo")
    void limpar() {
        assertThat(Texto.limpar(" ab-12 ç ")).isEqualTo("AB12C");
    }

    @ParameterizedTest(name = "{0} lido no lugar de {1}")
    @DisplayName("O lido no lugar de 0 é corrigido quando o esperado tem dígito ali")
    @CsvSource({"AB1O3, AB103", "0B103, OB103", "1M8GDM9AXKPO42788, 1M8GDM9AXKP042788"})
    void corrigePeloFormato(String lido, String esperado) {
        assertThat(Conferencia.conferir(lido, esperado))
                .isEqualTo(new Conferencia(true, esperado, esperado, java.util.List.of(), null));
    }

    @Test
    @DisplayName("confere mesmo com lixo em volta da leitura")
    void lixoEmVolta() {
        assertThat(Conferencia.conferir("LOTE: " + VIN + " |\n", VIN).confere()).isTrue();
    }

    @Test
    @DisplayName("caractere realmente diferente não confere e mostra a posição")
    void caractereTrocado() {
        Conferencia c = Conferencia.conferir("1M8GDM9AXKPX42788", VIN);
        assertThat(c.confere()).isFalse();
        assertThat(c.diferencas()).containsExactly(11);
        assertThat(c.lido()).isEqualTo("1M8GDM9AXKPX42788");
        assertThat(c.motivo()).isEqualTo("1 caractere(s) diferente(s)");
    }

    @Test
    @DisplayName("caractere perdido pelo OCR conta como 1 diferença, sem deslocar o resto")
    void caracterePerdido() {
        Conferencia c = Conferencia.conferir("1M8GDMAXKP042788", VIN); // sumiu o 9
        assertThat(c.diferencas()).containsExactly(6);
        assertThat(c.lido()).isEqualTo("1M8GDM_AXKP042788");
    }

    @Test
    @DisplayName("caractere a mais no meio também é 1 diferença")
    void caractereAMais() {
        assertThat(Conferencia.conferir("1M8GDM9AXXKP042788", VIN).diferencas()).hasSize(1);
    }

    @Test
    @DisplayName("correção de O/0 não pode mascarar troca de letra por letra")
    void letraPorLetra() {
        assertThat(Conferencia.conferir("ABCX", "ABCD").confere()).isFalse();
        assertThat(Conferencia.conferir("ABCO", "ABCD").confere()).isFalse();
    }

    @Test
    @DisplayName("leitura vazia ou esperado vazio não conferem")
    void vazios() {
        assertThat(Conferencia.conferir("", "ABCD").motivo()).isEqualTo("nada foi lido");
        assertThat(Conferencia.conferir("ABC", "  ").motivo()).isEqualTo("valor esperado vazio");
        assertThat(Conferencia.conferir("ABC", "ABCD").confere()).isFalse();
    }

    @Test
    @DisplayName("dígito verificador do VIN")
    void digitoVerificador() {
        assertThat(Vin.digitoVerificador(VIN)).as("exemplo clássico da norma").contains('X');
        assertThat(Vin.valido(VIN)).isTrue();
        assertThat(Vin.valido("11111111111111111")).as("outro exemplo conhecido").isTrue();
        assertThat(Vin.valido("1M8GDM9A1KP042788")).isFalse();
        assertThat(Vin.digitoVerificador("1M8GDM9AXKP04278")).as("16 caracteres").isEmpty();
        assertThat(Vin.digitoVerificador("1M8GDM9AXKP04278O")).as("letra O não existe em VIN").isEmpty();
    }
}
