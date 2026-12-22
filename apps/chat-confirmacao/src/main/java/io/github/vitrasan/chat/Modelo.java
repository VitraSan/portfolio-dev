package io.github.vitrasan.chat;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import java.util.List;

/** Chamada ao modelo. Interface própria para os testes usarem um roteiro, sem rede e sem custo. */
@FunctionalInterface
public interface Modelo {

    record Resposta(List<BetaContentBlock> conteudo, BetaStopReason parada) { }

    Resposta chamar(MessageCreateParams pedido);

    static Modelo daApi(AnthropicClient cliente) {
        return pedido -> {
            BetaMessage m = cliente.beta().messages().create(pedido);
            return new Resposta(m.content(), m.stopReason().orElse(BetaStopReason.END_TURN));
        };
    }
}
