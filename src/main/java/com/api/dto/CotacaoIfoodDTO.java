package com.api.dto;

import java.math.BigDecimal;

public record CotacaoIfoodDTO (
    BigDecimal valor,
    String quoteId
){}
