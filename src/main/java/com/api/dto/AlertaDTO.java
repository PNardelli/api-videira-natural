package com.api.dto;

public record AlertaDTO(
        String id,            // ex: "NOVO_CLIENTE_2026-12-30", "MENSALIDADE_VENCENDO"
        String tipo,          // LIMITE_MAQUINA | MENSALIDADE | PEDIDO_PAGAR_LOJA | NOVO_CLIENTE
        String severidade,    // INFO | WARN | CRITICAL
        String titulo,
        String mensagem,
        String origem,        // "Financeiro", "Pedidos", "Clientes"
        String tempoRelativo, // "hoje", "agora", "3d"
        String rota,          // "/financeiro", "/pedidos", "/clientes"
        boolean resolvido
) {}