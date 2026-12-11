package com.api.controller;

import com.api.dto.FeedbackCadastroResponse;
import com.api.dto.requests.FeedbackCadastroRequest;
import com.api.entity.Cliente;
import com.api.entity.FeedbackCadastro;
import com.api.repository.ClienteRepository;
import com.api.repository.FeedbackCadastroRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/feedbacks-cadastro")
public class FeedbackCadastroController {

    private final FeedbackCadastroRepository repository;

    @Autowired
    private ClienteRepository clienteRepository;

    public FeedbackCadastroController(FeedbackCadastroRepository repository) {
        this.repository = repository;
    }

    @PostMapping
    public ResponseEntity<?> criar(@RequestBody FeedbackCadastroRequest req) {
        if (req.notaApp() == null || req.notaApp() < 1 || req.notaApp() > 5
                || req.notaCadastro() == null || req.notaCadastro() < 1 || req.notaCadastro() > 5) {
            return ResponseEntity.badRequest().body("As notas devem estar entre 1 e 5 estrelas.");
        }

        FeedbackCadastro feedback = new FeedbackCadastro();
        feedback.setClienteId(req.clienteId());
        feedback.setNotaApp(req.notaApp());
        feedback.setNotaCadastro(req.notaCadastro());
        feedback.setTipoCadastro(req.tipoCadastro() != null ? req.tipoCadastro().trim().toUpperCase() : null);

        if (req.comentario() != null && !req.comentario().isBlank()) {
            String texto = req.comentario().trim();
            feedback.setComentario(texto.length() > 300 ? texto.substring(0, 300) : texto);
        }

        feedback.setCriadoEm(LocalDateTime.now());
        FeedbackCadastro salvo = repository.save(feedback);
        return ResponseEntity.status(HttpStatus.CREATED).body(salvo);
    }

    @GetMapping
    public List<FeedbackCadastroResponse> listarTodos() {
        List<FeedbackCadastro> lista = repository.findAllByOrderByCriadoEmDesc();

        // Carrega os nomes dos clientes em lote para evitar várias consultas ao banco
        Set<Long> ids = lista.stream()
                .map(FeedbackCadastro::getClienteId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, String> nomesPorId = clienteRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(
                        Cliente::getId,
                        c -> c.getNome() != null ? c.getNome() : "Cliente #" + c.getId()
                ));

        return lista.stream()
                .map(f -> new FeedbackCadastroResponse(
                        f.getId(),
                        f.getClienteId(),
                        f.getClienteId() != null
                                ? nomesPorId.getOrDefault(f.getClienteId(), "Cliente #" + f.getClienteId())
                                : "Visitante / Anônimo",
                        f.getNotaApp(),
                        f.getNotaCadastro(),
                        f.getTipoCadastro(),
                        f.getComentario(),
                        f.getCriadoEm()
                ))
                .toList();
    }
}