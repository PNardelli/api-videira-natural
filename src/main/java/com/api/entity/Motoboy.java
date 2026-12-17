package com.api.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Data
@Table(name = "motoboys")
public class Motoboy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 20)
    private String whatsapp;

    @Column(name = "placa_moto", nullable = false, length = 10)
    private String placaMoto;

    @Column(name = "cor_moto", nullable = false, length = 40)
    private String corMoto;

    @Column(name = "marca_moto", nullable = false, length = 60)
    private String marcaMoto;

    @Column(name = "login", unique = true, length = 80)
    private String login;

    @Column(name = "senha_hash", length = 255)
    private String senhaHash;

    @Column(name = "trocar_senha", nullable = false)
    private Boolean trocarSenha = true;

    @Column(nullable = false)
    private Boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

}