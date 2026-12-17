package com.api.controller;

import com.api.business.MotoboyService;
import com.api.dto.MotoboyHistoricoItemDTO;
import com.api.dto.PedidoMotoboyDTO;
import com.api.dto.requests.LoginMotoboyRequest;
import com.api.entity.Motoboy;
import com.api.entity.Pedido;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/motoboy")
public class MotoboyController {

    private final MotoboyService motoboyService;

    public MotoboyController(MotoboyService motoboyService) {
        this.motoboyService = motoboyService;
    }

    @GetMapping
    public ResponseEntity<List<Motoboy>> listar() {
        return ResponseEntity.ok(motoboyService.listarTodos());
    }

    @PostMapping
    public ResponseEntity<Motoboy> criar(@RequestBody Motoboy payload) {
        Motoboy criado = motoboyService.criar(payload);
        return ResponseEntity.status(HttpStatus.CREATED).body(criado);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Motoboy> atualizar(@PathVariable Long id, @RequestBody Motoboy payload) {
        return ResponseEntity.ok(motoboyService.atualizar(id, payload));
    }

    @GetMapping("/{id}/historico")
    public ResponseEntity<List<MotoboyHistoricoItemDTO>> historico(@PathVariable Long id) {
        return ResponseEntity.ok(motoboyService.buscarHistorico(id));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginMotoboyRequest request) {
        if (request.getLogin() == null || request.getLogin().isBlank()
                || request.getSenha() == null || request.getSenha().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Informe o login e a senha."));
        }

        try {
            Motoboy motoboy = motoboyService.autenticar(
                    request.getLogin().trim(),
                    request.getSenha()
            );

            boolean precisaTrocarSenha = Boolean.TRUE.equals(motoboy.getTrocarSenha())
                    || "123".equals(request.getSenha());

            Map<String, Object> dadosMotoboy = new LinkedHashMap<>();
            dadosMotoboy.put("id", motoboy.getId());
            dadosMotoboy.put("nome", motoboy.getNome());
            dadosMotoboy.put("login", motoboy.getLogin());
            dadosMotoboy.put("whatsapp", motoboy.getWhatsapp());
            dadosMotoboy.put("placaMoto", motoboy.getPlacaMoto());
            dadosMotoboy.put("corMoto", motoboy.getCorMoto());
            dadosMotoboy.put("marcaMoto", motoboy.getMarcaMoto());
            dadosMotoboy.put("trocarSenha", precisaTrocarSenha);

            return ResponseEntity.ok(Map.of(
                    "token", "motoboy-" + motoboy.getId() + "-" + System.currentTimeMillis(),
                    "trocarSenha", precisaTrocarSenha,
                    "motoboy", dadosMotoboy
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", e.getMessage() != null ? e.getMessage() : "Login ou senha inválidos."));
        }
    }

    @PostMapping("/trocar-senha")
    public ResponseEntity<?> trocarSenha(@RequestBody Map<String, Object> body) {
        return motoboyService.trocarSenha(body);
    }

    @GetMapping("/pedidos")
    public ResponseEntity<List<PedidoMotoboyDTO>> listarPedidos(@RequestParam Long motoboyId) {
        return ResponseEntity.ok(motoboyService.listarPedidosDoMotoboy(motoboyId));
    }

    @PostMapping("/pedidos/{pedidoId}/aceitar")
    public ResponseEntity<?> aceitarPedido(
            @PathVariable Long pedidoId,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        Long motoboyId = (body != null && body.get("motoboyId") != null)
                ? Long.valueOf(body.get("motoboyId").toString())
                : null;
        motoboyService.aceitarPedido(pedidoId, motoboyId);
        return ResponseEntity.ok(Map.of("message", "Pedido aceite com sucesso!"));
    }

    @PostMapping("/pedidos/{pedidoId}/entregar")
    public ResponseEntity<?> entregarPedido(
            @PathVariable Long pedidoId,
            @RequestBody Map<String, Object> body
    ) {
        String codigo = body.get("codigo") != null
                ? body.get("codigo").toString().replaceAll("\\D", "")
                : "";
        Long motoboyId = body.get("motoboyId") != null
                ? Long.valueOf(body.get("motoboyId").toString())
                : null;

        motoboyService.confirmarEntrega(pedidoId, motoboyId, codigo);
        return ResponseEntity.ok(Map.of("message", "Entrega confirmada com sucesso!"));
    }
}