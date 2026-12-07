package com.api.agenteIA.business;

import com.api.agenteIA.entity.ConhecimentoBot;
import com.api.agenteIA.repository.ConhecimentoBotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.*;

@Service
public class ConhecimentoIaService {

    private final ConhecimentoBotRepository conhecimentoRepository;

    public ConhecimentoIaService(ConhecimentoBotRepository conhecimentoRepository) {
        this.conhecimentoRepository = conhecimentoRepository;
    }

    public String obterBaseConhecimentoExtra() {
        return """
            - Loja física: Av. Gen. Mac Arthur, 475 - Imbiribeira, Recife - PE.
            - Itens a granel: exibidos e adicionados em porções de 100g (valor de 100g = valor do kg dividido por 10).
            - Cadastro e primeiro acesso: o cliente pode gerar/receber um token (senha provisória) e definir sua senha definitiva.
            - Observação de saúde: orientações de uso são informativas e de bem-estar geral, sem substituir avaliação médica ou nutricional.
            """;
    }

    public Optional<ConhecimentoBot> buscarConhecimentoAprovado(String pergunta) {
        String perguntaNorm = normalizar(pergunta);
        if (perguntaNorm.isBlank()) {
            return Optional.empty();
        }

        List<ConhecimentoBot> aprovados = conhecimentoRepository
                .findByStatusOrderByVezesPerguntadaDescAtualizadoEmDesc("APROVADO");

        ConhecimentoBot melhorMatch = null;
        int maiorPontuacao = 0;

        for (ConhecimentoBot item : aprovados) {
            int score = calcularPontuacaoMatch(perguntaNorm, item);
            if (score > maiorPontuacao) {
                maiorPontuacao = score;
                melhorMatch = item;
            }
        }

        return maiorPontuacao > 0 ? Optional.ofNullable(melhorMatch) : Optional.empty();
    }

    @Transactional
    public void registrarPerguntaPendente(String pergunta) {
        String limpa = pergunta != null ? pergunta.trim() : "";
        if (limpa.isBlank()) {
            return;
        }

        Optional<ConhecimentoBot> existente = conhecimentoRepository
                .findFirstByStatusAndPerguntaExemploIgnoreCase("PENDENTE", limpa);

        if (existente.isPresent()) {
            ConhecimentoBot pendente = existente.get();
            pendente.setVezesPerguntada(
                    (pendente.getVezesPerguntada() != null ? pendente.getVezesPerguntada() : 0) + 1
            );
            conhecimentoRepository.save(pendente);
            return;
        }

        ConhecimentoBot novaPendencia = new ConhecimentoBot();
        novaPendencia.setPerguntaExemplo(limpa);
        novaPendencia.setPalavrasChave(gerarPalavrasChaveSugeridas(limpa));
        novaPendencia.setStatus("PENDENTE");
        novaPendencia.setVezesPerguntada(1);
        conhecimentoRepository.save(novaPendencia);
    }

    public List<ConhecimentoBot> listarPendentes() {
        return conhecimentoRepository
                .findByStatusOrderByVezesPerguntadaDescAtualizadoEmDesc("PENDENTE");
    }

    public List<ConhecimentoBot> listarTodos() {
        return conhecimentoRepository.findAllByOrderByAtualizadoEmDesc();
    }

    @Transactional
    public ConhecimentoBot aprovarOuSalvarConhecimento(
            Long id,
            String perguntaExemplo,
            String palavrasChave,
            String respostaOficial,
            String produtoIds
    ) {
        ConhecimentoBot entidade = (id != null)
                ? conhecimentoRepository.findById(id).orElseGet(ConhecimentoBot::new)
                : new ConhecimentoBot();

        if (perguntaExemplo != null && !perguntaExemplo.isBlank()) {
            entidade.setPerguntaExemplo(perguntaExemplo.trim());
        }
        if (palavrasChave != null) {
            entidade.setPalavrasChave(palavrasChave.trim());
        }
        if (respostaOficial != null) {
            entidade.setRespostaOficial(respostaOficial.trim());
        }
        if (produtoIds != null) {
            entidade.setProdutoIds(produtoIds.trim());
        }

        entidade.setStatus("APROVADO");
        return conhecimentoRepository.save(entidade);
    }

    public List<Long> extrairProdutoIds(ConhecimentoBot conhecimento) {
        if (conhecimento == null || conhecimento.getProdutoIds() == null || conhecimento.getProdutoIds().isBlank()) {
            return List.of();
        }
        return Arrays.stream(conhecimento.getProdutoIds().split("[,;\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(s -> {
                    try {
                        return Long.parseLong(s);
                    } catch (NumberFormatException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private int calcularPontuacaoMatch(String perguntaNorm, ConhecimentoBot item) {
        int score = 0;

        String exemploNorm = normalizar(item.getPerguntaExemplo());
        if (!exemploNorm.isBlank() && (perguntaNorm.contains(exemploNorm) || exemploNorm.contains(perguntaNorm))) {
            score += 5;
        }

        if (item.getPalavrasChave() != null && !item.getPalavrasChave().isBlank()) {
            String[] chaves = item.getPalavrasChave().split(",");
            for (String chave : chaves) {
                String chaveNorm = normalizar(chave);
                if (chaveNorm.length() >= 2 && perguntaNorm.contains(chaveNorm)) {
                    score += 3;
                }
            }
        }

        return score;
    }

    private String gerarPalavrasChaveSugeridas(String pergunta) {
        Set<String> stopwords = Set.of(
                "para", "que", "serve", "qual", "quais", "tem", "temos", "voces", "vocês",
                "como", "onde", "uma", "umas", "uns", "dos", "das", "com", "por", "pra", "o", "a", "os", "as", "de", "do", "da"
        );
        return Arrays.stream(normalizar(pergunta).split("\\s+"))
                .map(String::trim)
                .filter(p -> p.length() > 2 && !stopwords.contains(p))
                .distinct()
                .limit(6)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
    }

    private String normalizar(String texto) {
        if (texto == null) return "";
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return semAcento.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}