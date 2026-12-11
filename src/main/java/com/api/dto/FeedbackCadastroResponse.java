package com.api.dto;

import java.time.LocalDateTime;

public record FeedbackCadastroResponse(
        Long id,
        Long clienteId,
        String nomeCliente,
        Integer notaApp,
        Integer notaCadastro,
        String tipoCadastro,
        String comentario,
        LocalDateTime criadoEm
) {}