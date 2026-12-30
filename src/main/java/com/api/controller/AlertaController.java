package com.api.controller;

import com.api.business.AlertaService;
import com.api.dto.AlertaDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/alertas")
public class AlertaController {

    private final AlertaService alertaService;

    public AlertaController(AlertaService alertaService) {
        this.alertaService = alertaService;
    }

    @GetMapping("/resumo")
    public ResponseEntity<List<AlertaDTO>> resumo() {
        return ResponseEntity.ok(alertaService.listarTodosAlertas());
    }

    @PostMapping("/resolver")
    public ResponseEntity<Void> resolver(@RequestBody ResolverRequest body) {
        alertaService.resolverAlertas(body != null ? body.ids() : List.of());
        return ResponseEntity.ok().build();
    }

    public record ResolverRequest(List<String> ids) {}
}