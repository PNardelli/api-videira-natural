package com.api.dto;

import java.math.BigDecimal;

public record FreteResponseDTO(
        BigDecimal valorFrete,
        double distanciaKm
){}
