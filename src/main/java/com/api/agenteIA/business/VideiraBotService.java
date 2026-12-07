package com.api.agenteIA.business;

import com.api.agenteIA.dto.BotConversaRequest;
import com.api.agenteIA.dto.BotConversaResponse;
import com.api.agenteIA.dto.ProdutoBotDTO;
import com.api.agenteIA.entity.ConhecimentoBot;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class VideiraBotService {

    private final CatalogoIaService catalogoIaService;
    private final ConhecimentoIaService conhecimentoIaService;
    private final Map<String, String> ultimoAssuntoPorSessao = new ConcurrentHashMap<>();

    public VideiraBotService(
            CatalogoIaService catalogoIaService,
            ConhecimentoIaService conhecimentoIaService
    ) {
        this.catalogoIaService = catalogoIaService;
        this.conhecimentoIaService = conhecimentoIaService;
    }

    public BotConversaResponse responder(BotConversaRequest request) {
        String sessaoId = (request != null && request.sessaoId() != null && !request.sessaoId().isBlank())
                ? request.sessaoId().trim()
                : "anonimo";

        String mensagemOriginal = request != null && request.mensagem() != null
                ? request.mensagem().trim()
                : "";

        if (mensagemOriginal.isBlank()) {
            return new BotConversaResponse(
                    "Como posso ajudar você hoje? Pergunte sobre produtos, usos, promoções ou disponibilidade.",
                    List.of()
            );
        }

        String mensagem = resolverContextoMensagem(sessaoId, mensagemOriginal);

        List<ProdutoBotDTO> catalogo = catalogoIaService.listarProdutosDisponiveis();

        // 1. Verifica conhecimento já aprovado/treinado pelo dono
        Optional<ConhecimentoBot> aprovadoOpt = conhecimentoIaService.buscarConhecimentoAprovado(mensagem);
        if (aprovadoOpt.isPresent()) {
            ConhecimentoBot conhecimento = aprovadoOpt.get();
            List<Long> idsVinculados = conhecimentoIaService.extrairProdutoIds(conhecimento);

            List<ProdutoBotDTO> produtosVinculados = catalogo.stream()
                    .filter(p -> p.id() != null && idsVinculados.contains(p.id()))
                    .limit(4)
                    .toList();

            if (produtosVinculados.isEmpty()) {
                produtosVinculados = buscarProdutosRelevantes(mensagem, catalogo, 4);
            }

            if (!produtosVinculados.isEmpty()) {
                ultimoAssuntoPorSessao.put(sessaoId, produtosVinculados.get(0).nome());
            } else if (conhecimento.getPerguntaExemplo() != null && !conhecimento.getPerguntaExemplo().isBlank()) {
                ultimoAssuntoPorSessao.put(sessaoId, conhecimento.getPerguntaExemplo());
            }

            String textoResposta = (conhecimento.getRespostaOficial() != null && !conhecimento.getRespostaOficial().isBlank())
                    ? conhecimento.getRespostaOficial().trim()
                    : "Encontrei estas opções relacionadas para você:";

            return new BotConversaResponse(textoResposta, produtosVinculados);
        }

        // 2. Busca direta no catálogo de produtos disponíveis
        List<ProdutoBotDTO> encontrados = buscarProdutosRelevantes(mensagem, catalogo, 6);
        if (!encontrados.isEmpty()) {
            ultimoAssuntoPorSessao.put(sessaoId, encontrados.get(0).nome());

            boolean pediuUsoOuBeneficio = normalizar(mensagem).contains("para que serve")
                    || normalizar(mensagem).contains("serve para")
                    || normalizar(mensagem).contains("beneficio")
                    || normalizar(mensagem).contains("como usar");

            if (pediuUsoOuBeneficio) {
                ProdutoBotDTO principal = encontrados.get(0);
                String desc = catalogoIaService.obterDescricaoProduto(principal.id());
                if (desc != null && !desc.isBlank()) {
                    return new BotConversaResponse(
                            "Sobre **" + principal.nome() + "**: " + desc,
                            encontrados.stream().limit(4).toList()
                    );
                }
            }

            return new BotConversaResponse(
                    "Encontrei estas opções disponíveis no catálogo. Toque em \"+ Adicionar\" para incluir no seu carrinho:",
                    encontrados
            );
        }

        // 3. Não soube responder -> registra na fila de validação do dono
        conhecimentoIaService.registrarPerguntaPendente(mensagem);

        return new BotConversaResponse(
                "Ainda não tenho essa resposta cadastrada por aqui, mas já enviei sua dúvida para o painel da Videira Natural para validarmos e adicionarmos à base. Posso te ajudar com outro produto ou categoria?",
                List.of()
        );
    }

    // METODOS PRIVADOS.
    private String resolverContextoMensagem(String sessaoId, String mensagem) {
        String norm = normalizar(mensagem);
        boolean pareceContinuacao = norm.startsWith("e ")
                || norm.equals("para que serve")
                || norm.equals("e para que serve")
                || norm.startsWith("como usa")
                || norm.startsWith("como toma")
                || norm.startsWith("qual o valor")
                || norm.startsWith("quanto custa");

        String ultimoAssunto = ultimoAssuntoPorSessao.get(sessaoId);
        if (pareceContinuacao && ultimoAssunto != null && !ultimoAssunto.isBlank()) {
            return mensagem + " (" + ultimoAssunto + ")";
        }
        return mensagem;
    }

    private List<ProdutoBotDTO> buscarProdutosRelevantes(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        String consultaNorm = normalizar(consulta);
        if (consultaNorm.isBlank() || catalogo.isEmpty()) {
            return List.of();
        }

        Set<String> stopwords = Set.of(
                "para", "que", "serve", "qual", "quais", "tem", "temos", "voces", "vocês",
                "como", "onde", "uma", "umas", "uns", "dos", "das", "com", "por", "pra",
                "de", "do", "da", "em", "no", "na", "os", "as", "e"
        );

        List<String> termos = Arrays.stream(consultaNorm.split("\\s+"))
                .map(String::trim)
                .filter(t -> t.length() >= 2 && !stopwords.contains(t))
                .distinct()
                .toList();

        if (termos.isEmpty()) {
            return List.of();
        }

        return catalogo.stream()
                .map(p -> {
                    String desc = catalogoIaService.obterDescricaoProduto(p.id());
                    String alvo = normalizar(
                            Objects.toString(p.nome(), "") + " " +
                                    Objects.toString(p.categoriaNome(), "") + " " +
                                    Objects.toString(desc, "")
                    );
                    int pontos = 0;
                    for (String termo : termos) {
                        if (alvo.contains(termo)) {
                            pontos += termo.length() >= 4 ? 3 : 1;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(entry -> entry.getValue() > 0)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limite)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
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