package com.api.repository;

import com.api.entity.FeedbackCadastro;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FeedbackCadastroRepository extends JpaRepository<FeedbackCadastro, Long> {
    List<FeedbackCadastro> findAllByOrderByCriadoEmDesc();
}