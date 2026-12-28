package com.api.repository;

import com.api.entity.ContaPagar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ContaPagarRepository extends JpaRepository<ContaPagar, Long> {

    // Retorna contas do mês selecionado + débitos não pagos de meses anteriores
    @Query("""
        SELECT c FROM ContaPagar c
        WHERE (c.vencimento BETWEEN :inicioMes AND :fimMes)
           OR (c.pago = false AND c.vencimento < :inicioMes)
        ORDER BY c.pago ASC, c.vencimento ASC, c.id DESC
    """)
    List<ContaPagar> buscarParaMesComRolagem(
            @Param("inicioMes") LocalDate inicioMes,
            @Param("fimMes") LocalDate fimMes
    );

    List<ContaPagar> findByRecorrenciaNotOrderByFornecedorAsc(String recorrencia);
}
