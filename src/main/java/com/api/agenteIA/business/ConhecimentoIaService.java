package com.api.agenteIA.business;

import com.api.agenteIA.dto.BotConversaRequest;
import com.api.agenteIA.dto.BotConversaResponse;
import com.api.agenteIA.dto.ItemCarrinhoBotDTO;
import com.api.agenteIA.dto.ProdutoBotDTO;
import com.api.agenteIA.entity.ConhecimentoBot;
import com.api.agenteIA.repository.ConhecimentoBotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ConhecimentoIaService {

    private static final Set<String> CHAVES_GENERICAS = Set.of(
            "sim", "nao", "não", "ok", "oi", "ola", "olá",
            "fazer", "faz", "tomar", "toma", "usar", "usa", "tem", "temos", "algo"
    );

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
            boolean melhorTemProdutos = temProdutosVinculados(melhorMatch);
            boolean atualTemProdutos = temProdutosVinculados(item);

            if (score > maiorPontuacao
                    || (score > 0 && score == maiorPontuacao && atualTemProdutos && !melhorTemProdutos)) {
                maiorPontuacao = score;
                melhorMatch = item;
            }
        }

        return maiorPontuacao >= 3 ? Optional.ofNullable(melhorMatch) : Optional.empty();
    }

    @Transactional
    public void registrarPerguntaPendente(String pergunta) {
        registrarPerguntaPendente(pergunta, null, null);
    }

    @Transactional
    public void registrarPerguntaPendente(String pergunta, String respostaSugerida, String produtoIds) {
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
            if ((pendente.getRespostaOficial() == null || pendente.getRespostaOficial().isBlank())
                    && respostaSugerida != null && !respostaSugerida.isBlank()) {
                pendente.setRespostaOficial(respostaSugerida.trim());
            }
            if ((pendente.getProdutoIds() == null || pendente.getProdutoIds().isBlank())
                    && produtoIds != null && !produtoIds.isBlank()) {
                pendente.setProdutoIds(produtoIds.trim());
            }
            conhecimentoRepository.save(pendente);
            return;
        }

        ConhecimentoBot novaPendencia = new ConhecimentoBot();
        novaPendencia.setPerguntaExemplo(limpa);
        novaPendencia.setPalavrasChave(gerarPalavrasChaveSugeridas(limpa));
        if (respostaSugerida != null && !respostaSugerida.isBlank()) {
            novaPendencia.setRespostaOficial(respostaSugerida.trim());
        }
        if (produtoIds != null && !produtoIds.isBlank()) {
            novaPendencia.setProdutoIds(produtoIds.trim());
        }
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
        } else if (entidade.getPerguntaExemplo() == null || entidade.getPerguntaExemplo().isBlank()) {
            entidade.setPerguntaExemplo(palavrasChave != null ? palavrasChave.trim() : "");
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

    private boolean temProdutosVinculados(ConhecimentoBot item) {
        return item != null && item.getProdutoIds() != null && !item.getProdutoIds().isBlank();
    }

    private int calcularPontuacaoMatch(String perguntaNorm, ConhecimentoBot item) {
        if (item == null || item.getPalavrasChave() == null || item.getPalavrasChave().isBlank()) {
            return 0;
        }

        int score = 0;
        Set<String> tokensPergunta = expandirTokensPluralSingular(
                new HashSet<>(Arrays.asList(perguntaNorm.split("\\s+")))
        );
        String[] chaves = item.getPalavrasChave().split(",");

        for (String chave : chaves) {
            String chaveNorm = normalizar(chave);
            if (chaveNorm.length() < 2 || CHAVES_GENERICAS.contains(chaveNorm)) {
                continue;
            }
            if (contemExpressaoInteira(perguntaNorm, chaveNorm)) {
                score += chaveNorm.contains(" ") ? 6 : 4;
            } else if (!chaveNorm.contains(" ") && tokensPergunta.contains(chaveNorm)) {
                score += 4;
            }
        }

        return score;
    }

    private Set<String> expandirTokensPluralSingular(Set<String> tokens) {
        Set<String> expandidos = new HashSet<>(tokens);
        for (String t : tokens) {
            if (t.length() > 3 && t.endsWith("s")) {
                expandidos.add(t.substring(0, t.length() - 1));
            }
        }
        return expandidos;
    }

    private boolean contemExpressaoInteira(String textoNorm, String expressaoNorm) {
        if (textoNorm.isBlank() || expressaoNorm.isBlank()) {
            return false;
        }
        return (" " + textoNorm + " ").contains(" " + expressaoNorm + " ");
    }

    private String gerarPalavrasChaveSugeridas(String pergunta) {
        Set<String> stopwords = Set.of(
                "para", "que", "serve", "qual", "quais", "tem", "temos", "voces", "vocês",
                "como", "onde", "uma", "umas", "uns", "dos", "das", "com", "por", "pra",
                "o", "a", "os", "as", "de", "do", "da", "em", "no", "na", "e"
        );
        return Arrays.stream(normalizar(pergunta).split("\\s+"))
                .map(String::trim)
                .filter(p -> p.length() > 2 && !stopwords.contains(p) && !CHAVES_GENERICAS.contains(p))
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

    @Transactional
    public void excluirConhecimento(Long id) {
        if (id != null && conhecimentoRepository.existsById(id)) {
            conhecimentoRepository.deleteById(id);
        }
    }
}