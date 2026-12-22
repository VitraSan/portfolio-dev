package io.github.vitrasan.rastreador.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * O caminho do carro pela linha, calculado sempre a partir do conjunto completo de eventos dele.
 *
 * <p>Como a conta depende só de quais eventos existem, e não da ordem em que chegaram, evento atrasado ou repetido
 * não muda o resultado. Um carro tem poucas dezenas de eventos, então refazer a conta é barato.
 *
 * <p>No máximo uma passagem fica aberta, e ela é sempre a última.
 */
public record Trajeto(List<Passagem> passagens) {

    private static final Comparator<Evento> PELA_HORA_DO_FATO = Comparator.comparing(Evento::quando)
            .thenComparing(Evento::tipo)
            .thenComparing(Evento::estacao)
            .thenComparing(Evento::id);

    public Trajeto {
        passagens = List.copyOf(passagens);
    }

    public static Trajeto de(Collection<Evento> eventos) {
        List<Passagem> passagens = new ArrayList<>();
        eventos.stream().distinct().sorted(PELA_HORA_DO_FATO).forEach(e -> {
            switch (e.tipo()) {
                case ENTRADA -> entrar(passagens, e);
                case SAIDA -> sair(passagens, e);
            }
        });
        return new Trajeto(passagens);
    }

    private static void entrar(List<Passagem> passagens, Evento e) {
        if (!passagens.isEmpty() && passagens.getLast().aberta()) {
            Passagem atual = passagens.getLast();
            if (atual.estacao() == e.estacao()) {
                return; // leitura repetida: vale a primeira
            }
            passagens.set(passagens.size() - 1, atual.fechar(e.quando(), true));
        }
        passagens.add(new Passagem(e.estacao(), e.quando(), null, false));
    }

    private static void sair(List<Passagem> passagens, Evento e) {
        for (int i = passagens.size() - 1; i >= 0; i--) {
            Passagem p = passagens.get(i);
            if (p.estacao() == e.estacao()) {
                if (p.aberta() || p.saidaPresumida()) {
                    passagens.set(i, p.fechar(e.quando(), false));
                }
                return;
            }
        }
        // a entrada nunca foi registrada; a passagem fica antes da aberta, que continua sendo a última
        boolean temAberta = !passagens.isEmpty() && passagens.getLast().aberta();
        passagens.add(passagens.size() - (temAberta ? 1 : 0), new Passagem(e.estacao(), null, e.quando(), false));
    }

    /** A estação em que o carro está agora; vazio entre estações ou depois de concluído. */
    public Optional<Passagem> atual() {
        return passagens.isEmpty() ? Optional.empty() : Optional.of(passagens.getLast()).filter(Passagem::aberta);
    }

    public Optional<Instant> concluidoEm() {
        return passagens.isEmpty() ? Optional.empty()
                : Optional.of(passagens.getLast()).filter(p -> p.estacao().ultima() && !p.aberta()).map(Passagem::saida);
    }
}
