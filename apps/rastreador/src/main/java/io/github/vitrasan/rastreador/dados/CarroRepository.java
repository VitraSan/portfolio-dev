package io.github.vitrasan.rastreador.dados;

import io.github.vitrasan.rastreador.dominio.Linha.NaEstacao;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface CarroRepository extends Repository<CarroGravado, String> {

    interface TempoPorEstacao {
        String getEstacao();
        long getQuantidade();
        double getSegundos();
    }

    CarroGravado save(CarroGravado carro);

    Optional<CarroGravado> findById(String numero);

    /** Sobe a versão mesmo que o trajeto não mude, para um evento simultâneo do mesmo carro não passar despercebido. */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select c from CarroGravado c where c.numero = :numero")
    Optional<CarroGravado> buscarParaAtualizar(String numero);

    @Query("""
            select new io.github.vitrasan.rastreador.dominio.Linha$NaEstacao(c.numero, p.estacao, p.entrada)
            from CarroGravado c join c.passagens p
            where p.saida is null""")
    List<NaEstacao> naLinha();

    @Query(nativeQuery = true, value = """
            select estacao, count(*) as quantidade,
                   cast(sum(extract(epoch from saida - entrada)) as double precision) as segundos
            from passagem
            where saida >= :desde and entrada is not null and not saida_presumida
            group by estacao""")
    List<TempoPorEstacao> temposDesde(Instant desde);

    long countByConcluidoEmNotNull();

    @Query(nativeQuery = true, value = """
            select coalesce(max(cast(numero as integer)), 0) from carro where numero ~ '^[0-9]{1,8}$'""")
    int maiorNumero();
}
