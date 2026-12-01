package com.api.dto;

import com.api.entity.Endereco;
import com.api.entity.Usuario;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class ClienteDTO {

    private String nome;
    private String sobreNome;
    private String email;
    private String whatsapp;
    private String dataNascimento;
    private Boolean ativo;
    private Boolean possuiConta;
    private Endereco endereco;

    //DADOS PARA APP
    private Usuario usuario;
}
