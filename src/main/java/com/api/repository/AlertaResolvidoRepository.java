package com.api.repository;

import com.api.entity.AlertaResolvido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Set;

public interface AlertaResolvidoRepository extends JpaRepository<AlertaResolvido, Long> {

    @Query("SELECT a.alertaId FROM AlertaResolvido a")
    Set<String> buscarTodosIdsResolvidos();

    boolean existsByAlertaId(String alertaId);

    @Modifying
    @Query("DELETE FROM AlertaResolvido a WHERE a.resolvidoEm < :limite")
    int deletarMaisAntigosQue(@Param("limite") LocalDateTime limite);
}