package com.api.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ParceirosDTO {

    private Long id;
    private String nomeParceiro;
    private String fotoUrl;
    private String descricao;
    private String ramo;
    private long percentualDesconto;
    private String instagram;
    private String whatsapp;
    private Boolean ativo;
}
