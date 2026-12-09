package com.api.agenteIA.dto;

import java.util.List;

public record BotConversaResponse(
        String resposta,
        List<ProdutoBotDTO> produtosSugeridos,
        List<ItemCarrinhoBotDTO> itensParaCarrinho
) {
    public BotConversaResponse(String resposta, List<ProdutoBotDTO> produtosSugeridos) {
        this(resposta, produtosSugeridos, List.of());
    }
}