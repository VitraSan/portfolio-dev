package io.github.vitrasan.chat;

import java.util.List;

/** O que a tela deve fazer depois de falar com o agente. */
public sealed interface Saida {

    record AcaoPendente(String id, String ferramenta, String resumo) { }

    record Resposta(String texto) implements Saida { }

    record Confirmar(List<AcaoPendente> acoes, String texto) implements Saida { }

    record Recusado(String texto) implements Saida { }
}
