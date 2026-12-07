package com.api.agenteIA.repository;

import com.api.agenteIA.entity.ConhecimentoBot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConhecimentoBotRepository extends JpaRepository<ConhecimentoBot, Long> {

    List<ConhecimentoBot> findByStatusOrderByVezesPerguntadaDescAtualizadoEmDesc(String status);

    Optional<ConhecimentoBot> findFirstByStatusAndPerguntaExemploIgnoreCase(String status, String perguntaExemplo);

    List<ConhecimentoBot> findAllByOrderByAtualizadoEmDesc();
}