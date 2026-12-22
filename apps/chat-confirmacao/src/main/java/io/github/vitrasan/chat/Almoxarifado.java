package io.github.vitrasan.chat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Domínio fictício de almoxarifado para a demo. Tudo em memória. */
public final class Almoxarifado {

    public record Item(String codigo, String descricao, int saldo) { }

    public enum StatusPedido { ABERTO, CANCELADO }

    public record Pedido(int id, String codigo, int quantidade, StatusPedido status) { }

    public record Baixa(String codigo, int quantidade, String motivo, String por) { }

    /** Regra de negócio violada: a mensagem volta para o modelo explicar ao usuário. */
    public static final class RegraVioladaException extends RuntimeException {
        RegraVioladaException(String mensagem) {
            super(mensagem);
        }
    }

    private final Map<String, Item> itens = new LinkedHashMap<>();
    private final Map<Integer, Pedido> pedidos = new LinkedHashMap<>();
    private final List<Baixa> baixas = new ArrayList<>();

    public Almoxarifado() {
        List.of(new Item("PAR-0001", "Parafuso M8 x 20", 1200),
                new Item("ARR-0002", "Arruela lisa 8 mm", 300),
                new Item("LUV-0003", "Luva de vaqueta", 12)).forEach(i -> itens.put(i.codigo(), i));
        List.of(new Pedido(101, "LUV-0003", 50, StatusPedido.ABERTO),
                new Pedido(102, "ARR-0002", 500, StatusPedido.ABERTO)).forEach(p -> pedidos.put(p.id(), p));
    }

    public List<Item> itens() {
        return List.copyOf(itens.values());
    }

    public Item item(String codigo) {
        Item item = itens.get(codigo.strip().toUpperCase(Locale.ROOT));
        if (item == null) {
            throw new RegraVioladaException("item %s não existe".formatted(codigo));
        }
        return item;
    }

    public List<Pedido> pedidosAbertos() {
        return pedidos.values().stream().filter(p -> p.status() == StatusPedido.ABERTO).toList();
    }

    public List<Baixa> baixas() {
        return List.copyOf(baixas);
    }

    public Item registrarBaixa(String codigo, int quantidade, String motivo, String usuario) {
        Item item = item(codigo);
        if (quantidade <= 0) {
            throw new RegraVioladaException("quantidade deve ser inteira e positiva");
        }
        if (quantidade > item.saldo()) {
            throw new RegraVioladaException("saldo insuficiente: há " + item.saldo());
        }
        Item atualizado = new Item(item.codigo(), item.descricao(), item.saldo() - quantidade);
        itens.put(item.codigo(), atualizado);
        baixas.add(new Baixa(item.codigo(), quantidade, motivo, usuario));
        return atualizado;
    }

    public Pedido cancelarPedido(int id) {
        Pedido p = pedidos.get(id);
        if (p == null) {
            throw new RegraVioladaException("pedido %d não existe".formatted(id));
        }
        if (p.status() != StatusPedido.ABERTO) {
            throw new RegraVioladaException("pedido %d já está %s".formatted(id, p.status()));
        }
        Pedido cancelado = new Pedido(p.id(), p.codigo(), p.quantidade(), StatusPedido.CANCELADO);
        pedidos.put(id, cancelado);
        return cancelado;
    }
}
