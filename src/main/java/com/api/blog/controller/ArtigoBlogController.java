package com.api.blog.controller;

import com.api.blog.entity.ArtigoBlog;
import com.api.blog.repository.ArtigoBlogRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.util.List;

@RestController
@RequestMapping("/api/blog")
public class ArtigoBlogController {

    private final ArtigoBlogRepository repo;

    public ArtigoBlogController(ArtigoBlogRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<ArtigoBlog> listarPublicados() {
        return repo.findByPublicadoTrueOrderByCriadoEmDesc();
    }

    @GetMapping("/{slug}")
    public ResponseEntity<ArtigoBlog> buscarPorSlug(@PathVariable String slug) {
        return repo.findBySlugAndPublicadoTrue(slug)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/admin")
    public List<ArtigoBlog> listarTodosAdmin() {
        return repo.findAllByOrderByCriadoEmDesc();
    }

    @PostMapping
    public ArtigoBlog salvar(@RequestBody ArtigoBlog artigo) {
        if (artigo.getSlug() == null || artigo.getSlug().isBlank()) {
            artigo.setSlug(gerarSlug(artigo.getTitulo()));
        }
        return repo.save(artigo);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        repo.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private String gerarSlug(String texto) {
        if (texto == null) return "artigo";
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("[\\p{InCombiningDiacriticalMarks}]", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }
}
