package io.github.vitrasan.chat;

import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.messages.BetaTool;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Uma ferramenta oferecida ao modelo. A entrada chega como JSON e só vira o record tipado aqui:
 * se faltar campo ou vier tipo errado, a conversão falha antes de tocar nos dados.
 *
 * @param resumo texto para a tela de confirmação; presente só em ferramenta que ALTERA dados
 */
record Ferramenta<E>(
        BetaTool definicao,
        Class<E> tipoDaEntrada,
        Optional<Function<E, String>> resumo,
        Function<E, Object> acao) {

    record Consulta(String codigo) { }

    record Nenhuma() { }

    record Baixa(String codigo, int quantidade, String motivo) { }

    record Cancelamento(int id) { }

    private static final ObjectMapper JSON = new ObjectMapper();

    boolean alteraDados() {
        return resumo.isPresent();
    }

    String nome() {
        return definicao.name();
    }

    String resumir(JsonValue entrada) {
        return resumo.orElseThrow().apply(converter(entrada));
    }

    String executar(JsonValue entrada) {
        try {
            return JSON.writeValueAsString(acao.apply(converter(entrada)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private E converter(JsonValue entrada) {
        return entrada.convert(tipoDaEntrada);
    }

    static List<Ferramenta<?>> doAlmoxarifado(Almoxarifado db, String usuario) {
        return List.of(
                leitura("consultar_estoque", "Consulta saldo de itens do almoxarifado. Sem código, lista todos os itens.",
                        Map.of("codigo", Map.of("type", List.of("string", "null"),
                                "description", "Código do item, ex.: PAR-0001, ou null para todos")),
                        Consulta.class, e -> e.codigo() == null ? db.itens() : db.item(e.codigo())),
                leitura("listar_pedidos", "Lista pedidos de compra abertos.",
                        Map.of(), Nenhuma.class, e -> db.pedidosAbertos()),
                escrita("registrar_baixa",
                        "Dá baixa (retira) uma quantidade de um item do estoque. Altera dados: exige confirmação do usuário.",
                        Map.of("codigo", Map.of("type", "string"),
                                "quantidade", Map.of("type", "integer", "description", "Quantidade positiva"),
                                "motivo", Map.of("type", "string")),
                        Baixa.class,
                        e -> "Baixar %d de %s (motivo: %s)".formatted(e.quantidade(), e.codigo(), e.motivo()),
                        e -> db.registrarBaixa(e.codigo(), e.quantidade(), e.motivo(), usuario)),
                escrita("cancelar_pedido",
                        "Cancela um pedido de compra aberto. Altera dados: exige confirmação do usuário.",
                        Map.of("id", Map.of("type", "integer")),
                        Cancelamento.class,
                        e -> "Cancelar o pedido %d".formatted(e.id()),
                        e -> db.cancelarPedido(e.id())));
    }

    private static <E> Ferramenta<E> leitura(String nome, String descricao, Map<String, ?> campos,
            Class<E> tipo, Function<E, Object> acao) {
        return new Ferramenta<>(definir(nome, descricao, campos), tipo, Optional.empty(), acao);
    }

    private static <E> Ferramenta<E> escrita(String nome, String descricao, Map<String, ?> campos,
            Class<E> tipo, Function<E, String> resumo, Function<E, Object> acao) {
        return new Ferramenta<>(definir(nome, descricao, campos), tipo, Optional.of(resumo), acao);
    }

    /** strict: a API garante que a entrada segue o schema. Exige todos os campos e nenhum a mais. */
    private static BetaTool definir(String nome, String descricao, Map<String, ?> campos) {
        BetaTool.InputSchema.Properties.Builder propriedades = BetaTool.InputSchema.Properties.builder();
        campos.forEach((campo, schema) -> propriedades.putAdditionalProperty(campo, JsonValue.from(schema)));
        return BetaTool.builder()
                .name(nome)
                .description(descricao)
                .strict(true)
                .inputSchema(BetaTool.InputSchema.builder()
                        .properties(propriedades.build())
                        .required(campos.keySet().stream().sorted().toList())
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build())
                .build();
    }
}
