package br.com.condomais.auth.repository;

import br.com.condomais.auth.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {
    // Busca global por CPF (usada no login inicial antes de saber o condomínio)
    Optional<Usuario> findByCpf(String cpf);

    // Login e SecurityFilter: o condomínio vem junto porque o acesso depende de ele estar ativo
    @Query("select u from Usuario u left join fetch u.condominio where u.cpf = :cpf")
    Optional<Usuario> findComCondominioByCpf(@Param("cpf") String cpf);

    // Busca isolada por condomínio
    List<Usuario> findByCondominioId(UUID condominioId);

    List<Usuario> findByCondominioIdOrderByNomeAsc(UUID condominioId);

    Optional<Usuario> findByIdAndCondominioId(UUID id, UUID condominioId);

    List<Usuario> findByCondominioIdIn(Collection<UUID> condominioIds);

    // Status nulo (registros antigos) conta como ativo, como em Usuario.isAtivo()
    @Query("select count(u) > 0 from Usuario u where u.apartamento.id = :apartamentoId and (u.status is null or u.status <> 'INATIVO')")
    boolean existeMoradorAtivoNaUnidade(@Param("apartamentoId") UUID apartamentoId);

    // Moradores ativos da unidade, proprietários primeiro
    @Query("select u from Usuario u where u.apartamento.id = :apartamentoId and (u.status is null or u.status <> 'INATIVO') " +
            "order by case when u.vinculo = 'PROPRIETARIO' then 0 else 1 end, u.nome")
    List<Usuario> listarMoradoresAtivosDaUnidade(@Param("apartamentoId") UUID apartamentoId);

    // Possíveis destinatários de encomenda do condomínio (leitura de etiqueta): a mesma regra de
    // listarMoradoresAtivosDaUnidade (ativo e com unidade; inclui o ADMIN que mora no condomínio), para todas as unidades.
    // Uma consulta só: unidade e torre vêm junto (sem N+1). A torre é opcional (EDIFICIO e HORIZONTAL).
    @Query("select u from Usuario u join fetch u.apartamento a left join fetch a.torre " +
            "where a.condominio.id = :condominioId and (u.status is null or u.status <> 'INATIVO') " +
            "order by u.nome")
    List<Usuario> listarDestinatariosAtivosDoCondominio(@Param("condominioId") UUID condominioId);
}
