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

    private static final String MENSAGEM_FALLBACK =
            "Desculpa por isso, eu não entendi, sou uma IA aprendendo, pode ser mais específico?";

    private final CatalogoIaService catalogoIaService;
    private final ConhecimentoIaService conhecimentoIaService;

    private final Map<String, String> ultimoAssuntoPorSessao = new ConcurrentHashMap<>();
    private final Map<String, Set<Long>> produtosJaMostradosPorSessao = new ConcurrentHashMap<>();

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
                    "Como posso ajudar hoje? Pergunta sobre chás, ervas, temperos, benefícios ou o que é bom para o dia a dia.",
                    List.of()
            );
        }

        String mensagem = resolverContextoMensagem(sessaoId, mensagemOriginal);
        String mensagemNorm = normalizar(mensagem);

        boolean pediuOutro = mensagemNorm.contains("outro")
                || mensagemNorm.contains("outra")
                || mensagemNorm.contains("mais algum")
                || mensagemNorm.contains("mais alguma")
                || mensagemNorm.contains("tem mais")
                || mensagemNorm.contains("alguma outra opcao")
                || mensagemNorm.contains("outra opcao");

        List<ProdutoBotDTO> catalogo = catalogoIaService.listarProdutosDisponiveis();

        // 1. Verifica conhecimento já aprovado/treinado pelo dono
        Optional<ConhecimentoBot> aprovadoOpt = conhecimentoIaService.buscarConhecimentoAprovado(mensagem);
        if (aprovadoOpt.isEmpty() && !mensagem.equals(mensagemOriginal)) {
            aprovadoOpt = conhecimentoIaService.buscarConhecimentoAprovado(mensagemOriginal);
        }

        if (aprovadoOpt.isPresent()) {
            ConhecimentoBot conhecimento = aprovadoOpt.get();
            List<Long> idsVinculados = conhecimentoIaService.extrairProdutoIds(conhecimento);

            Map<Long, ProdutoBotDTO> porId = catalogo.stream()
                    .filter(p -> p.id() != null)
                    .collect(Collectors.toMap(ProdutoBotDTO::id, p -> p, (a, b) -> a));

            List<ProdutoBotDTO> produtosVinculados = idsVinculados.stream()
                    .filter(Objects::nonNull)
                    .map(porId::get)
                    .filter(Objects::nonNull)
                    .distinct()
                    .limit(4)
                    .toList();

            if (pediuOutro) {
                Set<Long> jaMostrados = produtosJaMostradosPorSessao.getOrDefault(sessaoId, Set.of());
                produtosVinculados = produtosVinculados.stream()
                        .filter(p -> p.id() == null || !jaMostrados.contains(p.id()))
                        .toList();
            }

            registrarProdutosMostrados(sessaoId, produtosVinculados);

            if (!produtosVinculados.isEmpty()) {
                ultimoAssuntoPorSessao.put(sessaoId, produtosVinculados.get(0).nome());
            } else if (conhecimento.getPerguntaExemplo() != null && !conhecimento.getPerguntaExemplo().isBlank()) {
                ultimoAssuntoPorSessao.put(sessaoId, conhecimento.getPerguntaExemplo());
            }

            String textoResposta = (conhecimento.getRespostaOficial() != null && !conhecimento.getRespostaOficial().isBlank())
                    ? conhecimento.getRespostaOficial().trim()
                    : "Encontrei estas opções relacionadas para ti:";

            return new BotConversaResponse(textoResposta, produtosVinculados);
        }

        // 2. Busca direta no catálogo de produtos disponíveis (somente quando há correspondência real)
        Set<Long> jaMostrados = produtosJaMostradosPorSessao.getOrDefault(sessaoId, Set.of());
        List<ProdutoBotDTO> encontrados = buscarProdutosRelevantes(mensagem, catalogo, 6).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!encontrados.isEmpty()) {
            registrarProdutosMostrados(sessaoId, encontrados);
            ultimoAssuntoPorSessao.put(sessaoId, encontrados.get(0).nome());

            boolean pediuUsoOuBeneficio = ehPerguntaPopularDeUsoOuBeneficio(mensagemNorm);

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
                    "Encontrei estas opções disponíveis no catálogo. Toca em \"+ Adicionar\" para incluir no teu carrinho:",
                    encontrados
            );
        }

        if (pediuOutro) {
            return new BotConversaResponse(
                    "No momento não encontrei outras opções diferentes para esse assunto no catálogo. Queres perguntar sobre outro tema ou produto?",
                    List.of()
            );
        }

        // 3. Não soube responder -> registra pendência (se não for ruído curto) e retorna fallback
        if (deveRegistrarPendencia(mensagemNorm)) {
            conhecimentoIaService.registrarPerguntaPendente(mensagem);
        }

        return new BotConversaResponse(MENSAGEM_FALLBACK, List.of());
    }

    // METODOS PRIVADOS
    private boolean deveRegistrarPendencia(String norm) {
        if (norm.isBlank() || norm.length() < 3) {
            return false;
        }
        Set<String> ruidos = Set.of(
                "oi", "ola", "oii", "oiii", "ok", "okay", "blz", "beleza",
                "valeu", "obrigado", "obrigada", "vlw", "sim", "nao", "não", "teste"
        );
        return !ruidos.contains(norm);
    }

    private boolean ehPerguntaPopularDeUsoOuBeneficio(String norm) {
        return norm.contains("para que serve")
                || norm.contains("serve para")
                || norm.contains("beneficio")
                || norm.contains("como usar")
                || norm.contains("como toma")
                || norm.contains("como tomar")
                || norm.contains("como prepara")
                || norm.contains("como preparar")
                || norm.contains("o que e bom para")
                || norm.contains("oque e bom para")
                || norm.contains("bom para")
                || norm.contains("o que eu posso tomar")
                || norm.contains("o que posso tomar")
                || norm.contains("oque eu posso tomar")
                || norm.contains("oque posso tomar")
                || norm.contains("posso tomar para")
                || norm.contains("tomar para")
                || norm.contains("eu quero saber")
                || norm.contains("quero saber");
    }

    private String resolverContextoMensagem(String sessaoId, String mensagem) {
        String norm = normalizar(mensagem);
        boolean pareceContinuacao = norm.startsWith("e ")
                || norm.equals("para que serve")
                || norm.equals("e para que serve")
                || norm.startsWith("como usa")
                || norm.startsWith("como toma")
                || norm.startsWith("como tomar")
                || norm.startsWith("qual o valor")
                || norm.startsWith("quanto custa")
                || norm.contains("outro")
                || norm.contains("outra")
                || norm.contains("mais algum")
                || norm.contains("mais alguma")
                || norm.contains("tem mais")
                || norm.contains("indica");

        String ultimoAssunto = ultimoAssuntoPorSessao.get(sessaoId);
        if (pareceContinuacao && ultimoAssunto != null && !ultimoAssunto.isBlank()) {
            return ultimoAssunto + " " + mensagem;
        }
        return mensagem;
    }

    private void registrarProdutosMostrados(String sessaoId, List<ProdutoBotDTO> produtos) {
        if (produtos == null || produtos.isEmpty()) return;
        Set<Long> set = produtosJaMostradosPorSessao.computeIfAbsent(sessaoId, k -> ConcurrentHashMap.newKeySet());
        for (ProdutoBotDTO p : produtos) {
            if (p.id() != null) {
                set.add(p.id());
            }
        }
    }

    private List<ProdutoBotDTO> buscarProdutosRelevantes(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        String consultaNorm = normalizar(consulta);
        if (consultaNorm.isBlank() || catalogo.isEmpty()) {
            return List.of();
        }

        Set<String> stopwords = Set.of(
                "para", "que", "serve", "qual", "quais", "tem", "temos", "voces", "vocês",
                "como", "onde", "uma", "umas", "uns", "dos", "das", "com", "por", "pra",
                "de", "do", "da", "em", "no", "na", "os", "as", "e",
                "eu", "quero", "saber", "bom", "boa", "posso", "pode", "tomar", "toma",
                "usar", "usa", "preparar", "prepara", "cha", "chá", "natural", "naturais",
                "produto", "produtos", "algum", "alguma", "outro", "outra", "outros", "outras",
                "mais", "indicar", "indica", "ajuda", "ajudar", "mostrar", "mostra"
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