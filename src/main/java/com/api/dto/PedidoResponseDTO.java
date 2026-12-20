package com.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PedidoResponseDTO(
        Long id,
        Long clienteId,
        String clienteNome,
        String whatsapp,
        String produto,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String cep,
        BigDecimal subtotal,
        BigDecimal desconto,
        BigDecimal totalFinal,
        BigDecimal valorFrete,
        String linkPagamento,
        String canalVenda,
        String tipoEntrega,
        String formaPagamento,
        String etapa,
        String observacao,
        String quoteId,
        String trackingUrl,
        LocalDateTime dataHora,
        List<ItemPedidoResponseDTO> itens
) {}
