package com.api.agenteIA.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "tb_conhecimento_bot")
public class ConhecimentoBot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "TEXT")
    private String perguntaExemplo;

    @Column(columnDefinition = "TEXT")
    private String palavrasChave;

    @Column(columnDefinition = "TEXT")
    private String respostaOficial;

    private String produtoIds;

    @Column(nullable = false)
    private String status = "PENDENTE"; // PENDENTE | APROVADO

    @Column(nullable = false)
    private Integer vezesPerguntada = 1;

    private LocalDateTime atualizadoEm;

    @PrePersist
    @PreUpdate
    protected void aoSalvar() {
        this.atualizadoEm = LocalDateTime.now();
        if (this.status == null || this.status.isBlank()) {
            this.status = "PENDENTE";
        }
        if (this.vezesPerguntada == null || this.vezesPerguntada < 1) {
            this.vezesPerguntada = 1;
        }
    }
}