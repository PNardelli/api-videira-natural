package com.api.agenteIA.controller;

import com.api.agenteIA.business.ConhecimentoIaService;
import com.api.agenteIA.business.VideiraBotService;
import com.api.agenteIA.dto.BotConversaRequest;
import com.api.agenteIA.dto.BotConversaResponse;
import com.api.agenteIA.entity.ConhecimentoBot;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bot")
@CrossOrigin(origins = "*")
public class VideiraBotController {

    private final VideiraBotService videiraBotService;
    private final ConhecimentoIaService conhecimentoIaService;

    public VideiraBotController(
            VideiraBotService videiraBotService,
            ConhecimentoIaService conhecimentoIaService
    ) {
        this.videiraBotService = videiraBotService;
        this.conhecimentoIaService = conhecimentoIaService;
    }

    @PostMapping("/conversa")
    public ResponseEntity<BotConversaResponse> conversar(@RequestBody BotConversaRequest request) {
        return ResponseEntity.ok(videiraBotService.responder(request));
    }

    @GetMapping("/conhecimentos/pendentes")
    public ResponseEntity<List<ConhecimentoBot>> listarPendentes() {
        return ResponseEntity.ok(conhecimentoIaService.listarPendentes());
    }

    @GetMapping("/conhecimentos")
    public ResponseEntity<List<ConhecimentoBot>> listarTodos() {
        return ResponseEntity.ok(conhecimentoIaService.listarTodos());
    }

    @PostMapping("/conhecimentos/aprovar")
    public ResponseEntity<ConhecimentoBot> aprovarConhecimento(@RequestBody ConhecimentoBot payload) {
        ConhecimentoBot salvo = conhecimentoIaService.aprovarOuSalvarConhecimento(
                payload.getId(),
                payload.getPerguntaExemplo(),
                payload.getPalavrasChave(),
                payload.getRespostaOficial(),
                payload.getProdutoIds()
        );
        return ResponseEntity.ok(salvo);
    }

    @DeleteMapping("/conhecimentos/{id}")
    public ResponseEntity<Void> excluirConhecimento(@PathVariable Long id) {
        conhecimentoIaService.excluirConhecimento(id);
        return ResponseEntity.noContent().build();
    }
}