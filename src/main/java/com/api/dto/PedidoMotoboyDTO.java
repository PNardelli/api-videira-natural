package com.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PedidoMotoboyDTO(
        Long id,
        String etapa,
        LocalDateTime dataHora,
        String cliente,
        BigDecimal valorFrete,
        Double distanciaKm,
        String tipoEntrega,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String cep,
        String observacao,
        Long motoboyId
) {}
