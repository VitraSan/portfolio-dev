package io.github.vitrasan.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessageParam;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlock;
import com.anthropic.models.beta.messages.BetaToolResultBlockParam;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AgenteTest {

    /** Modelo roteirizado: devolve as respostas em ordem e guarda o que recebeu. */
    private final Deque<Modelo.Resposta> roteiro = new ArrayDeque<>();
    private final List<MessageCreateParams> recebidos = new ArrayList<>();
    private final Almoxarifado db = new Almoxarifado();
    private final Agente agente = agente(8);

    private Agente agente(int maxVoltas) {
        return new Agente(p -> {
            recebidos.add(p);
            return roteiro.remove();
        }, db, "demo", maxVoltas);
    }

    private static Modelo.Resposta texto(String t) {
        return new Modelo.Resposta(
                List.of(BetaContentBlock.ofText(BetaTextBlock.builder().text(t).citations(List.of()).build())),
                BetaStopReason.END_TURN);
    }

    private static BetaContentBlock chamada(String id, String nome, Map<String, ?> entrada) {
        return BetaContentBlock.ofToolUse(
                BetaToolUseBlock.builder().id(id).name(nome).input(JsonValue.from(entrada)).build());
    }

    private static Modelo.Resposta ferramentas(BetaContentBlock... chamadas) {
        return new Modelo.Resposta(List.of(chamadas), BetaStopReason.TOOL_USE);
    }

    private List<BetaToolResultBlockParam> ultimosResultados() {
        BetaMessageParam ultima = recebidos.getLast().messages().getLast();
        assertThat(ultima.isUser()).isTrue();
        return ultima.asUser().content().asContentBlockParams().stream()
                .map(BetaContentBlockParam::asToolResult).toList();
    }

    private static String conteudo(BetaToolResultBlockParam r) {
        return r.content().orElseThrow().asString();
    }

    @Test
    @DisplayName("leitura roda sem pedir confirmação")
    void leitura() {
        roteiro.add(ferramentas(chamada("t1", "consultar_estoque", Map.of("codigo", "PAR-0001"))));
        roteiro.add(texto("Há 1200."));
        assertThat(agente.enviar("saldo do parafuso?")).isEqualTo(new Saida.Resposta("Há 1200."));
        assertThat(conteudo(ultimosResultados().getFirst())).contains("\"saldo\":1200");
    }

    @Test
    @DisplayName("escrita para e só executa depois de confirmar")
    void escrita() {
        roteiro.add(ferramentas(chamada("t1", "registrar_baixa",
                Map.of("codigo", "PAR-0001", "quantidade", 200, "motivo", "linha 2"))));
        roteiro.add(texto("Baixa feita."));

        assertThat(agente.enviar("baixa 200 parafusos para a linha 2")).isEqualTo(new Saida.Confirmar(
                List.of(new Saida.AcaoPendente("t1", "registrar_baixa", "Baixar 200 de PAR-0001 (motivo: linha 2)")), ""));
        assertThat(db.item("PAR-0001").saldo()).as("nada pode mudar antes da confirmação").isEqualTo(1200);
        assertThatThrownBy(() -> agente.enviar("outra coisa")).hasMessageContaining("aguardando confirmação");

        assertThat(agente.decidir(Set.of("t1"))).isEqualTo(new Saida.Resposta("Baixa feita."));
        assertThat(db.item("PAR-0001").saldo()).isEqualTo(1000);
        assertThat(db.baixas()).containsExactly(new Almoxarifado.Baixa("PAR-0001", 200, "linha 2", "demo"));
        assertThatThrownBy(() -> agente.decidir(Set.of("t1"))).as("não roda duas vezes").hasMessage("nenhuma ação pendente");
    }

    @Test
    @DisplayName("ação não confirmada é recusa: não altera nada e avisa o modelo")
    void recusa() {
        roteiro.add(ferramentas(chamada("t1", "cancelar_pedido", Map.of("id", 101))));
        roteiro.add(texto("Ok, não cancelei."));
        agente.enviar("cancela o pedido 101");
        agente.decidir(Set.of());
        assertThat(db.pedidosAbertos()).hasSize(2);
        BetaToolResultBlockParam r = ultimosResultados().getFirst();
        assertThat(r.isError()).contains(true);
        assertThat(conteudo(r)).contains("RECUSOU");
    }

    @Test
    @DisplayName("leitura e escrita no mesmo turno: resultados voltam numa única mensagem")
    void turnoMisto() {
        roteiro.add(ferramentas(
                chamada("t1", "listar_pedidos", Map.of()),
                chamada("t2", "cancelar_pedido", Map.of("id", 102)),
                chamada("t3", "cancelar_pedido", Map.of("id", 101))));
        roteiro.add(texto("Cancelei o 102."));
        assertThat(agente.enviar("cancela os pedidos")).isInstanceOfSatisfying(Saida.Confirmar.class,
                c -> assertThat(c.acoes()).extracting(Saida.AcaoPendente::id).containsExactly("t2", "t3"));
        agente.decidir(Set.of("t2"));
        assertThat(ultimosResultados()).extracting(BetaToolResultBlockParam::toolUseId).containsExactly("t1", "t2", "t3");
        assertThat(db.pedidosAbertos()).extracting(Almoxarifado.Pedido::id).containsExactly(101);
    }

    @Test
    @DisplayName("erro de negócio e ferramenta desconhecida voltam como erro, sem quebrar o loop")
    void erros() {
        roteiro.add(ferramentas(
                chamada("t0", "apagar_tudo", Map.of()),
                chamada("t1", "registrar_baixa", Map.of("codigo", "LUV-0003", "quantidade", 999, "motivo", "x"))));
        roteiro.add(texto("Saldo insuficiente."));
        agente.enviar("baixa 999 luvas");
        agente.decidir(Set.of("t1"));
        assertThat(ultimosResultados()).allSatisfy(r -> assertThat(r.isError()).contains(true));
        assertThat(ultimosResultados()).extracting(AgenteTest::conteudo)
                .containsExactly("ferramenta desconhecida: apagar_tudo", "falha: saldo insuficiente: há 12");
        assertThat(db.item("LUV-0003").saldo()).isEqualTo(12);
    }

    @Test
    @DisplayName("recusa do modelo não fica no histórico")
    void recusaDoModelo() {
        roteiro.add(new Modelo.Resposta(List.of(), BetaStopReason.REFUSAL));
        assertThat(agente.enviar("pedido estranho")).isInstanceOf(Saida.Recusado.class);
        assertThat(agente.historico()).isEmpty();
    }

    @Test
    @DisplayName("pedido usa o modelo padrão, fallback, ferramentas estritas e o conteúdo completo do assistente")
    void pedido() {
        roteiro.add(ferramentas(chamada("t1", "listar_pedidos", Map.of())));
        roteiro.add(texto("Dois pedidos."));
        agente.enviar("pedidos?");
        MessageCreateParams p = recebidos.getLast();
        assertThat(p.model()).isEqualTo(Agente.MODELO);
        assertThat(p.fallbacks().orElseThrow().isDefault()).isTrue();
        assertThat(p.tools().orElseThrow()).hasSize(4).allSatisfy(t -> assertThat(t.asBetaTool().strict()).contains(true));
        assertThat(p.messages().get(1).asAssistant().content().asContentBlockParams().getFirst().isToolUse()).isTrue();
    }

    @Test
    @DisplayName("loop infinito de ferramentas é interrompido")
    void loopInfinito() {
        for (int i = 0; i < 10; i++) {
            roteiro.add(ferramentas(chamada("t" + i, "listar_pedidos", Map.of())));
        }
        assertThat(agente(3).enviar("?")).isInstanceOfSatisfying(Saida.Resposta.class,
                r -> assertThat(r.texto()).contains("muitas voltas"));
        assertThat(recebidos).hasSize(3);
    }
}
