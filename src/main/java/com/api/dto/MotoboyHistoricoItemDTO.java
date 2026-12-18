package com.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MotoboyHistoricoItemDTO(
        Long id,
        Long pedidoId,
        String status,
        String endereco,
        LocalDateTime dataHora,
        BigDecimal valorFrete,
        Double distanciaKm
) {}