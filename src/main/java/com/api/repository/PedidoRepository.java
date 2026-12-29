package com.api.repository;

import com.api.entity.Pedido;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    @EntityGraph(attributePaths = {"itens"})
    @Query("""
    SELECT p FROM Pedido p
    WHERE p.etapa NOT IN (com.api.eNum.StatusPedido.FINALIZADO, com.api.eNum.StatusPedido.CANCELADO)
       OR p.dataHora >= :dataLimite
    ORDER BY p.dataHora DESC
""")
    List<Pedido> findRecentesComItens(@Param("dataLimite") LocalDateTime dataLimite);

    Optional<Pedido> findByIfoodOrderId(String ifoodOrderId);

    List<Pedido> findByMotoboyIdOrderByDataHoraDesc(Long motoboyId);

    @Query("SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.itens WHERE p.motoboyId = :motoboyId ORDER BY p.dataHora DESC")
    List<Pedido> buscarPedidosDoMotoboyComItens(@Param("motoboyId") Long motoboyId);

}
