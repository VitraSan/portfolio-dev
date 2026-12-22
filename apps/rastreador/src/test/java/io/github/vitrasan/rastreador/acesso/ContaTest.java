package io.github.vitrasan.rastreador.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.vitrasan.rastreador.dominio.Estacao;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ContaTest {

    private static Conta conta(Perfil perfil, Estacao estacao) {
        return new Conta("x", "x", true, false, "X", perfil, estacao, 1);
    }

    @Test
    @DisplayName("operador só na própria estação, líder em todas, administrador em nenhuma")
    void registro() {
        assertThat(Arrays.stream(Estacao.values()).filter(conta(Perfil.OPERADOR, Estacao.TESTE)::podeRegistrarEm))
                .containsExactly(Estacao.TESTE);
        assertThat(Estacao.values()).allMatch(conta(Perfil.LIDER, null)::podeRegistrarEm);
        assertThat(Estacao.values()).noneMatch(conta(Perfil.ADMIN, null)::podeRegistrarEm);
    }
}
