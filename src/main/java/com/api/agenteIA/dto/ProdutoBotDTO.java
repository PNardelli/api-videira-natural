package com.api.agenteIA.dto;

import java.math.BigDecimal;

public record ProdutoBotDTO(
        Long id,
        String nome,
        String categoriaNome,
        BigDecimal preco,
        BigDecimal precoOriginal,
        Boolean emPromocao,
        BigDecimal valorPromocional,
        String unidadeVenda,
        Integer estoque,
        boolean vendaPorPeso,
        String img
) {}