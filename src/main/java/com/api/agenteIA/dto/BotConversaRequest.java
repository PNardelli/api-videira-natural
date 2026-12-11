package com.api.agenteIA.dto;

public record BotConversaRequest(
        String sessaoId,
        String mensagem,
        Long clienteId,
        String clienteNome,
        Double subtotalAtual
) {}