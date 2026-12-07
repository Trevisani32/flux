package com.flux.acesso.interno;

import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarComTravaPorId(@Param("id") Long id);

    /**
     * Trava (até o fim da transação) o e-mail informado, para dois cadastros ou trocas
     * simultâneos com o mesmo endereço não colidirem na restrição UNIQUE.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext(:email))", nativeQuery = true)
    Integer travarEmail(@Param("email") String email);

    @Modifying
    @Query("delete from Usuario u where u.emailConfirmadoEm is null and u.criadoEm < :limite")
    int apagarNaoConfirmadosCriadosAntesDe(@Param("limite") Instant limite);

    /**
     * Fatia 08a: se o usuário é uma demonstração, por projeção. Não carrega a entidade: quem trava a linha depois, na mesma
     * transação, precisa lê-la já travada (a entidade gerenciada não se recarrega).
     */
    boolean existsByIdAndDemoExpiraEmIsNotNull(Long id);

    /** Fatia 08a: a criação de demonstrações é uma de cada vez (o teto). */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtextextended('demo:criacao', 0))", nativeQuery = true)
    Integer travarCriacaoDeDemos();

    @Query("select count(u) from Usuario u where u.demoExpiraEm > :agora")
    long contarDemosAtivas(@Param("agora") Instant agora);

    /** A condição demoExpiraEm não nula fica na consulta: o usuário comum nunca sai por aqui. */
    @Modifying
    @Query("delete from Usuario u where u.demoExpiraEm is not null and u.demoExpiraEm <= :agora")
    int apagarDemosVencidas(@Param("agora") Instant agora);
}
