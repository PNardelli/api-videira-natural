package com.api.agenteIA.dto;

import java.util.List;

public record BotConversaResponse(
        String resposta,
        List<ProdutoBotDTO> produtosSugeridos
) {}