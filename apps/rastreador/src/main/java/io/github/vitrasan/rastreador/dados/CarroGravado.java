package io.github.vitrasan.rastreador.dados;

import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Passagem;
import io.github.vitrasan.rastreador.dominio.Trajeto;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Trajeto já calculado do carro, para o painel não refazer a conta de todos a cada segundo. */
@Entity
@Table(name = "carro")
class CarroGravado {

    @Embeddable
    record PassagemGravada(@Enumerated(EnumType.STRING) Estacao estacao, Instant entrada, Instant saida, boolean saidaPresumida) { }

    @Id
    private String numero;
    private Instant concluidoEm;
    /** Se dois consumidores mexerem no mesmo carro ao mesmo tempo, o segundo falha e tenta de novo. */
    @Version
    private Long versao;

    @ElementCollection
    @CollectionTable(name = "passagem", joinColumns = @JoinColumn(name = "carro"))
    @OrderColumn(name = "ordem")
    private List<PassagemGravada> passagens = new ArrayList<>();

    protected CarroGravado() { }

    CarroGravado(String numero) {
        this.numero = numero;
    }

    void atualizar(Trajeto trajeto) {
        concluidoEm = trajeto.concluidoEm().orElse(null);
        List<PassagemGravada> novas = trajeto.passagens().stream()
                .map(p -> new PassagemGravada(p.estacao(), p.entrada(), p.saida(), p.saidaPresumida())).toList();
        if (!novas.equals(passagens)) {
            passagens.clear();
            passagens.addAll(novas);
        }
    }

    Trajeto trajeto() {
        return new Trajeto(passagens.stream()
                .map(p -> new Passagem(p.estacao(), p.entrada(), p.saida(), p.saidaPresumida())).toList());
    }
}
