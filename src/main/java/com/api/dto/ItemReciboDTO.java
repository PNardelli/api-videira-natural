package com.api.dto;

import java.math.BigDecimal;

public record ItemReciboDTO(
        String nomeProduto,
        String quantidadeFormatada, // ex.: "200g", "1 kg", "2 un."
        BigDecimal valorUnitario,
        BigDecimal subtotal,
        BigDecimal desconto
) {}
