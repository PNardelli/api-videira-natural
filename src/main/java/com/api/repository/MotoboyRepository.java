package com.api.repository;

import com.api.entity.Motoboy;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MotoboyRepository extends JpaRepository<Motoboy, Long> {

    List<Motoboy> findAllByOrderByNomeAsc();
    boolean existsByPlacaMotoIgnoreCase(String placaMoto);

    boolean existsByLoginIgnoreCase(String login);
    Optional<Motoboy> findByLoginIgnoreCase(String login);
    Optional<Motoboy> findByWhatsapp(String whatsapp);
}
