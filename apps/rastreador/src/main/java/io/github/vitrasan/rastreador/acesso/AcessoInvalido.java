package io.github.vitrasan.rastreador.acesso;

/** Pedido sobre contas que não pode ser atendido; a mensagem é para quem pediu. */
public class AcessoInvalido extends RuntimeException {

    public AcessoInvalido(String mensagem) {
        super(mensagem);
    }
}
