package io.github.vitrasan.rastreador.dados;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface EventoRepository extends Repository<EventoGravado, UUID> {

    /**
     * O banco decide se o evento é novo, numa instrução só. Consultar antes e gravar depois deixaria uma brecha entre
     * as duas operações.
     *
     * @return 1 se gravou, 0 se o evento já existia
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into evento (id, carro, estacao, tipo, quando)
            values (:id, :carro, :estacao, :tipo, :quando)
            on conflict (id) do nothing""")
    int gravarSeNovo(UUID id, String carro, String estacao, String tipo, Instant quando);

    List<EventoGravado> findByCarro(String carro);
}
