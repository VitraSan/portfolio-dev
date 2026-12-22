package io.github.vitrasan.chat;

import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessageParam;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaToolResultBlockParam;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.messages.Model;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Assistente com ferramentas em que NENHUMA escrita roda sem o usuário confirmar.
 *
 * <p>Loop manual da Messages API (não o tool runner) justamente para ter o ponto de parada:
 * <ul>
 *   <li>ferramenta de leitura roda na hora;</li>
 *   <li>ferramenta de escrita vira "ação pendente" e o loop para até o usuário confirmar ou recusar;</li>
 *   <li>recusa volta para o modelo como resultado da ferramenta, para ele explicar e seguir.</li>
 * </ul>
 */
public final class Agente {

    public static final Model MODELO = Model.CLAUDE_OPUS_5_6;
    private static final int MAX_VOLTAS_PADRAO = 8;
    private static final String SISTEMA = """
            Você é o assistente do almoxarifado. Responda em português, de forma curta.
            Use as ferramentas para consultar dados reais; nunca invente saldo ou pedido.
            Ferramentas que alteram dados (registrar_baixa, cancelar_pedido) só rodam depois que o usuário confirma na tela;
            chame a ferramenta normalmente e o sistema cuida da confirmação. Se o usuário recusar, não tente de novo sem ele pedir.""";

    private record Turno(List<BetaToolUseBlock> pendentes, List<BetaToolResultBlockParam> resultados) { }

    private final Modelo modelo;
    private final int maxVoltas;
    private final Map<String, Ferramenta<?>> ferramentas = new LinkedHashMap<>();
    private final List<BetaMessageParam> historico = new ArrayList<>();
    private Turno aguardando;

    public Agente(Modelo modelo, Almoxarifado db, String usuario) {
        this(modelo, db, usuario, MAX_VOLTAS_PADRAO);
    }

    Agente(Modelo modelo, Almoxarifado db, String usuario, int maxVoltas) {
        this.modelo = modelo;
        this.maxVoltas = maxVoltas;
        Ferramenta.doAlmoxarifado(db, usuario).forEach(f -> ferramentas.put(f.nome(), f));
    }

    List<BetaMessageParam> historico() {
        return List.copyOf(historico);
    }

    public Saida enviar(String texto) {
        if (aguardando != null) {
            throw new IllegalStateException("há ação aguardando confirmação: confirme ou recuse antes de continuar");
        }
        historico.add(BetaMessageParam.ofUser(texto));
        return conversar();
    }

    /** @param confirmadas ids das ações aprovadas; toda ação fora do conjunto conta como recusada */
    public Saida decidir(Set<String> confirmadas) {
        if (aguardando == null) {
            throw new IllegalStateException("nenhuma ação pendente");
        }
        Turno turno = aguardando;
        aguardando = null;
        for (BetaToolUseBlock chamada : turno.pendentes()) {
            turno.resultados().add(confirmadas.contains(chamada.id())
                    ? rodar(chamada)
                    : resultado(chamada, "O usuário RECUSOU esta ação. Nada foi alterado.", true));
        }
        devolver(turno.resultados());
        return conversar();
    }

    private Saida conversar() {
        for (int volta = 0; volta < maxVoltas; volta++) {
            Modelo.Resposta r = modelo.chamar(pedido());
            if (r.parada().equals(BetaStopReason.REFUSAL)) {
                // o pedido recusado sai do histórico; o usuário reformula
                historico.removeLast();
                return new Saida.Recusado("Não consigo ajudar com esse pedido. Tente reformular.");
            }
            // o conteúdo volta inteiro (inclusive blocos de raciocínio), nunca só o texto
            historico.add(BetaMessageParam.ofAssistantOfContentBlockParams(
                    r.conteudo().stream().map(BetaContentBlock::toParam).toList()));
            String texto = texto(r.conteudo());
            if (r.parada().equals(BetaStopReason.PAUSE_TURN)) {
                continue;
            }
            if (r.parada().equals(BetaStopReason.MAX_TOKENS)) {
                return new Saida.Resposta(texto + "\n[resposta cortada pelo limite de tamanho]");
            }
            List<BetaToolUseBlock> chamadas = r.conteudo().stream().flatMap(b -> b.toolUse().stream()).toList();
            if (chamadas.isEmpty()) {
                return new Saida.Resposta(texto);
            }
            Turno turno = separar(chamadas);
            if (!turno.pendentes().isEmpty()) {
                aguardando = turno;
                return new Saida.Confirmar(turno.pendentes().stream().map(this::descrever).toList(), texto);
            }
            devolver(turno.resultados());
        }
        return new Saida.Resposta("Parei: muitas voltas seguidas de ferramenta sem resposta final.");
    }

    /** Roda as leituras e guarda as escritas para o usuário decidir. */
    private Turno separar(List<BetaToolUseBlock> chamadas) {
        Turno turno = new Turno(new ArrayList<>(), new ArrayList<>());
        for (BetaToolUseBlock chamada : chamadas) {
            Ferramenta<?> f = ferramentas.get(chamada.name());
            if (f != null && f.alteraDados()) {
                turno.pendentes().add(chamada);
            } else {
                turno.resultados().add(rodar(chamada));
            }
        }
        return turno;
    }

    private Saida.AcaoPendente descrever(BetaToolUseBlock chamada) {
        return new Saida.AcaoPendente(chamada.id(), chamada.name(),
                ferramentas.get(chamada.name()).resumir(chamada._input()));
    }

    private BetaToolResultBlockParam rodar(BetaToolUseBlock chamada) {
        Ferramenta<?> f = ferramentas.get(chamada.name());
        if (f == null) {
            return resultado(chamada, "ferramenta desconhecida: " + chamada.name(), true);
        }
        try {
            return resultado(chamada, f.executar(chamada._input()), false);
        } catch (RuntimeException e) {
            return resultado(chamada, "falha: " + e.getMessage(), true);
        }
    }

    /** Todos os resultados do mesmo turno vão numa única mensagem. */
    private void devolver(List<BetaToolResultBlockParam> resultados) {
        historico.add(BetaMessageParam.ofUserOfContentBlockParams(
                resultados.stream().map(BetaContentBlockParam::ofToolResult).toList()));
    }

    private MessageCreateParams pedido() {
        MessageCreateParams.Builder p = MessageCreateParams.builder()
                .model(MODELO)
                .maxTokens(16_000)
                .system(SISTEMA)
                .messages(List.copyOf(historico))
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
                // se o classificador recusar, a própria API tenta o modelo reserva adequado
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault();
        ferramentas.values().forEach(f -> p.addTool(f.definicao()));
        return p.build();
    }

    private static BetaToolResultBlockParam resultado(BetaToolUseBlock chamada, String conteudo, boolean erro) {
        return BetaToolResultBlockParam.builder().toolUseId(chamada.id()).content(conteudo).isError(erro).build();
    }

    private static String texto(List<BetaContentBlock> conteudo) {
        return conteudo.stream().flatMap(b -> b.text().stream()).map(t -> t.text())
                .collect(Collectors.joining("\n")).strip();
    }
}
