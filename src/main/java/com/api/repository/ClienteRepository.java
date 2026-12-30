package com.api.repository;

import com.api.dto.ClienteDTO;
import com.api.entity.Cliente;
import com.api.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    Cliente save(Cliente cliente);

    boolean existsByWhatsapp(String whatsapp);

    @Query("""
    SELECT u FROM Usuario u
    JOIN FETCH u.cliente c
    WHERE u.login = :whatsapp
      AND c IS NOT NULL
""")
    Optional<Usuario> buscarPorWhatsappComCliente(@Param("whatsapp") String whatsapp);

    // Para EDIÇÕES: Verifica se existe em outro ID
    boolean existsByWhatsappOrEmailAndIdNot(String whatsapp, String email, Long id);

    @Query("SELECT c FROM Cliente c WHERE c.ativo = true ORDER BY c.nome ASC")
    List<Cliente> buscarClientesAtivos();

    @Query("""
    SELECT c FROM Cliente c
    WHERE LOWER(c.nome) LIKE LOWER(CONCAT('%', :termo, '%'))
       OR c.whatsapp LIKE CONCAT('%', :termo, '%')
""")
    List<Cliente> buscarPorNomeOuWhatsapp(@Param("termo") String termo);

    @Query("""
    SELECT c FROM Cliente c
    WHERE c.whatsapp = :whatsapp
""")
    Optional<Cliente> buscarPorWhatsapp(@Param("whatsapp") String whatsapp);

    @Query(value = """
    SELECT COUNT(*)
    FROM tb_cliente
    WHERE data_criacao IS NOT NULL
      AND LEFT(TRIM(data_criacao), 7) = :anoMes
    """, nativeQuery = true)
    long contarCadastradosNoMes(@Param("anoMes") String anoMes);

    @Query(value = """
    SELECT COUNT(*)
    FROM tb_cliente
    WHERE data_criacao IS NOT NULL
      AND LEFT(TRIM(data_criacao), 10) = :dataIso
    """, nativeQuery = true)
    long contarCadastradosNoDia(@Param("dataIso") String dataIso);

}
