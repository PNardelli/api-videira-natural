package com.api.apiExterno.ifood.controller;

import com.api.apiExterno.ifood.business.IfoodEntregaParceiraService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/integracao/ifood")
@CrossOrigin(origins = "*")
public class IfoodController {

    @Autowired
    private IfoodEntregaParceiraService ifoodEntregaParceiraService;

    @PostMapping("/entrega-parceira/{pedidoId}")
    public ResponseEntity<?> solicitarEntregaParceira(@PathVariable Long pedidoId) {
        try {
            Map<String, Object> resultado = ifoodEntregaParceiraService.acionarEntregaParceiraPorPedidoId(pedidoId);
            return ResponseEntity.ok(resultado);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Erro ao acionar entrega parceira no iFood."));
        }
    }
}