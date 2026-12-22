package io.github.vitrasan.rastreador.dados;

import io.github.vitrasan.rastreador.RastreadorProperties;
import io.github.vitrasan.rastreador.dominio.Estacao;
import io.github.vitrasan.rastreador.dominio.Evento;
import io.github.vitrasan.rastreador.dominio.Linha;
import io.github.vitrasan.rastreador.dominio.Linha.Encerradas;
import io.github.vitrasan.rastreador.dominio.Linha.NaEstacao;
import io.github.vitrasan.rastreador.dominio.Trajeto;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso do rastreador. */
@Service
@Transactional(readOnly = true)
public class Rastreamento {

    private final EventoRepository eventos;
    private final CarroRepository carros;
    private final RastreadorProperties config;
    private final Clock relogio;

    Rastreamento(EventoRepository eventos, CarroRepository carros, RastreadorProperties config, Clock relogio) {
        this.eventos = eventos;
        this.carros = carros;
        this.config = config;
        this.relogio = relogio;
    }

    /**
     * O evento e o trajeto recalculado são gravados na mesma transação: ou os dois ficam, ou nenhum.
     *
     * @return falso se o evento já tinha sido registrado
     */
    @Transactional
    public boolean registrar(Evento e) {
        if (eventos.gravarSeNovo(e.id(), e.carro(), e.estacao().name(), e.tipo().name(), e.quando()) == 0) {
            return false;
        }
        CarroGravado carro = carros.buscarParaAtualizar(e.carro()).orElseGet(() -> new CarroGravado(e.carro()));
        carro.atualizar(Trajeto.de(eventos.findByCarro(e.carro()).stream().map(EventoGravado::paraEvento).toList()));
        carros.save(carro);
        return true;
    }

    public Linha linha() {
        Instant agora = relogio.instant();
        List<Encerradas> encerradas = carros.temposDesde(agora.minus(config.janela())).stream()
                .map(t -> new Encerradas(Estacao.valueOf(t.getEstacao()), t.getQuantidade(), t.getSegundos())).toList();
        return Linha.montar(carros.naLinha(), encerradas, carros.countByConcluidoEmNotNull(), config.limite(), agora);
    }

    public Optional<Trajeto> trajeto(String carro) {
        return carros.findById(carro).map(CarroGravado::trajeto);
    }

    public List<NaEstacao> naLinha() {
        return carros.naLinha();
    }

    public int maiorNumero() {
        return carros.maiorNumero();
    }
}
