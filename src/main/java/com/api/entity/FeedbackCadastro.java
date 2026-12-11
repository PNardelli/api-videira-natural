package com.api.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Data
@Table(name = "feedback_cadastro")
public class FeedbackCadastro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "nota_app", nullable = false)
    private Integer notaApp;

    @Column(name = "nota_cadastro", nullable = false)
    private Integer notaCadastro;

    @Column(name = "tipo_cadastro", length = 20)
    private String tipoCadastro;

    @Column(name = "comentario", length = 300)
    private String comentario;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();
}