package com.api.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Data
@Table(
        name = "tb_alerta_resolvido",
        indexes = {
                @Index(name = "idx_alerta_resolvido_data", columnList = "resolvido_em")
        }
)
public class AlertaResolvido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alerta_id", nullable = false, unique = true, length = 120)
    private String alertaId;

    @Column(name = "resolvido_em", nullable = false)
    private LocalDateTime resolvidoEm;

    public AlertaResolvido() {}

    public AlertaResolvido(String alertaId, LocalDateTime resolvidoEm) {
        this.alertaId = alertaId;
        this.resolvidoEm = resolvidoEm;
    }
}