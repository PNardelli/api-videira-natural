package com.api.blog.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "tb_artigos_blog")
public class ArtigoBlog {

    @EqualsAndHashCode.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titulo;

    @Column(nullable = false, unique = true)
    private String slug;

    private String categoria = "Dicas";
    private String tempoLeitura = "1 min";
    private String imagemCapaUrl;
    private String imagemSecundariaUrl;

    @Column(length = 500)
    private String resumo;

    @Column(columnDefinition = "TEXT")
    private String conteudoHtml;

    @Column(columnDefinition = "TEXT")
    private String topicosJson = "[]";

    @Column(columnDefinition = "TEXT")
    private String dicaVideira;

    @Column(columnDefinition = "TEXT")
    private String produtosIdsJson = "[]";

    @Column(columnDefinition = "TEXT")
    private String vejaTambemJson = "[]";

    private Integer coinsRecompensa = 0;
    private Boolean destaque = false;
    private Boolean publicado = true;
    private LocalDateTime criadoEm = LocalDateTime.now();

    private LocalDateTime atualizadoEm;
}