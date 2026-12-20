package com.api.dto;

import java.math.BigDecimal;

public record ItemPedidoResponseDTO(
        Long id,
        BigDecimal quantidade,
        BigDecimal precoUnitario,
        String nomeProduto,
        Long produtoFornecedorId,
        Long produtoId,
        String statusReserva,
        BigDecimal subtotal,
        String imagemUrl
) {}