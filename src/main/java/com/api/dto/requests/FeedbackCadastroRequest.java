package com.api.dto.requests;

public record FeedbackCadastroRequest(
        Long clienteId,
        Integer notaApp,
        Integer notaCadastro,
        String tipoCadastro,
        String comentario
) {}