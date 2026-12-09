package com.api.apiExterno.ifood.dto;

import java.math.BigDecimal;

public record ItemIfoodDTO(
        String externalCode,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice
) {}
