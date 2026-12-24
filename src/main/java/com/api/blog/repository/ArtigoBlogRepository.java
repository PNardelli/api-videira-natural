package com.api.blog.repository;

import com.api.blog.entity.ArtigoBlog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ArtigoBlogRepository extends JpaRepository<ArtigoBlog, Long> {
    List<ArtigoBlog> findByPublicadoTrueOrderByCriadoEmDesc();
    Optional<ArtigoBlog> findBySlugAndPublicadoTrue(String slug);
    List<ArtigoBlog> findAllByOrderByCriadoEmDesc();

    List<ArtigoBlog> findAllByPublicadoTrueOrderByAtualizadoEmDesc();


}
