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

    private static final Set<String> STOPWORDS = Set.of(
            "para", "que", "serve", "qual", "quais", "tem", "temos", "voces", "vocês",
            "como", "onde", "uma", "umas", "uns", "dos", "das", "com", "por", "pra",
            "de", "do", "da", "em", "no", "na", "os", "as", "e", "o", "a",
            "eu", "quero", "saber", "bom", "boa", "posso", "pode", "tomar", "toma",
            "usar", "usa", "preparar", "prepara", "fazer", "faz", "cha", "chá",
            "produto", "produtos", "algum", "alguma", "outro", "outra", "outros", "outras",
            "mais", "indicar", "indica", "indique", "ajuda", "ajudar", "mostrar", "mostra",
            "dele", "dela", "deles", "delas", "tenha", "ter", "sobre", "voce", "você",
            "me", "diga", "fale", "algo", "preciso", "nao", "não", "consigo", "estou",
            "ando", "muito", "pouco", "hoje", "agora", "desses", "dessas", "entre"
    );

    private final CatalogoIaService catalogoIaService;
    private final ConhecimentoIaService conhecimentoIaService;

    private final Map<String, List<ProdutoBotDTO>> contextoProdutosPorSessao = new ConcurrentHashMap<>();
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
                    "Como posso ajudar você hoje? Pergunte por um produto, objetivo, chá ou tempero.",
                    List.of()
            );
        }

        String mensagemNorm = normalizar(mensagemOriginal);
        boolean pediuOutro = pediuMaisOpcoes(mensagemNorm);

        List<ProdutoBotDTO> catalogo = catalogoIaService.listarProdutosDisponiveis();
        Set<Long> jaMostrados = produtosJaMostradosPorSessao.getOrDefault(sessaoId, Set.of());
        List<ProdutoBotDTO> emContexto = atualizarProdutosDoContexto(
                contextoProdutosPorSessao.getOrDefault(sessaoId, List.of()),
                catalogo
        );

        // 1. Contra-resposta sobre os produtos ativos na conversa atual
        if (!emContexto.isEmpty()) {
            Optional<BotConversaResponse> contraResposta = tentarResolverContraResposta(
                    sessaoId, mensagemNorm, emContexto, jaMostrados, pediuOutro
            );
            if (contraResposta.isPresent()) {
                return contraResposta.get();
            }
        }

        // 2. Palavras-chave treinadas -> Produtos vinculados com ID
        Optional<ConhecimentoBot> aprovadoOpt = conhecimentoIaService.buscarConhecimentoAprovado(mensagemOriginal);
        if (aprovadoOpt.isPresent()) {
            ConhecimentoBot conhecimento = aprovadoOpt.get();
            List<Long> idsVinculados = conhecimentoIaService.extrairProdutoIds(conhecimento);

            Map<Long, ProdutoBotDTO> porId = catalogo.stream()
                    .filter(p -> p.id() != null)
                    .collect(Collectors.toMap(ProdutoBotDTO::id, p -> p, (a, b) -> a));

            List<ProdutoBotDTO> vinculados = idsVinculados.stream()
                    .filter(Objects::nonNull)
                    .map(porId::get)
                    .filter(Objects::nonNull)
                    .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                    .distinct()
                    .limit(6)
                    .toList();

            if (!vinculados.isEmpty()) {
                contextoProdutosPorSessao.put(sessaoId, vinculados);
                registrarMostrados(sessaoId, vinculados);
            }

            String respostaManual = conhecimento.getRespostaOficial() != null
                    ? conhecimento.getRespostaOficial().trim()
                    : "";

            if (!respostaManual.isBlank()) {
                return new BotConversaResponse(respostaManual, vinculados);
            }

            if (vinculados.size() == 1) {
                return montarRespostaDetalheProduto(vinculados.get(0), vinculados);
            }

            if (vinculados.size() >= 2) {
                String nomes = formatarListaNomes(vinculados);
                return new BotConversaResponse(
                        "Aqui está " + nomes + ". Qual você quer saber mais ou tem alguma preferência?",
                        vinculados
                );
            }
        }

        // 3. Nome específico de produto no catálogo
        List<ProdutoBotDTO> porNome = buscarPorNomeProduto(mensagemOriginal, catalogo, 6).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porNome.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, porNome);
            registrarMostrados(sessaoId, porNome);
            return montarRespostaDetalheProduto(porNome.get(0), porNome);
        }

        // 4. Busca por descrição / categoria com palavra inteira
        List<ProdutoBotDTO> porDescricao = buscarPorDescricaoOuCategoria(mensagemOriginal, catalogo, 5).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porDescricao.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, porDescricao);
            registrarMostrados(sessaoId, porDescricao);

            if (porDescricao.size() == 1) {
                return montarRespostaDetalheProduto(porDescricao.get(0), porDescricao);
            }

            String nomes = formatarListaNomes(porDescricao);
            return new BotConversaResponse(
                    "Encontrei estas opções: " + nomes + ". Quer detalhes de algum deles?",
                    porDescricao
            );
        }

        if (pediuOutro) {
            return new BotConversaResponse(
                    "No momento não encontrei outras opções diferentes para esse assunto. Quer perguntar por outro produto?",
                    List.of()
            );
        }

        return new BotConversaResponse(MENSAGEM_FALLBACK, List.of());
    }

    private Optional<BotConversaResponse> tentarResolverContraResposta(
            String sessaoId,
            String mensagemNorm,
            List<ProdutoBotDTO> emContexto,
            Set<Long> jaMostrados,
            boolean pediuOutro
    ) {
        if (pediuOutro) {
            List<ProdutoBotDTO> restantes = emContexto.stream()
                    .filter(p -> p.id() == null || !jaMostrados.contains(p.id()))
                    .toList();
            if (!restantes.isEmpty()) {
                registrarMostrados(sessaoId, restantes);
                return Optional.of(montarRespostaDetalheProduto(restantes.get(0), restantes));
            }
            return Optional.empty();
        }

        List<ProdutoBotDTO> escolhidosPorNome = buscarPorNomeProduto(mensagemNorm, emContexto, 4);
        if (!escolhidosPorNome.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, escolhidosPorNome);
            registrarMostrados(sessaoId, escolhidosPorNome);
            return Optional.of(montarRespostaDetalheProduto(escolhidosPorNome.get(0), escolhidosPorNome));
        }

        if (emContexto.size() == 1 && ehPerguntaSobreItemAtual(mensagemNorm)) {
            ProdutoBotDTO atual = emContexto.get(0);
            return Optional.of(montarRespostaDetalheProduto(atual, List.of(atual)));
        }

        if (mensagemNorm.contains("mais barato") || mensagemNorm.contains("mais em conta") || mensagemNorm.contains("menor preco")) {
            ProdutoBotDTO maisBarato = emContexto.stream()
                    .filter(p -> p.preco() != null)
                    .min(Comparator.comparing(ProdutoBotDTO::preco))
                    .orElse(emContexto.get(0));
            contextoProdutosPorSessao.put(sessaoId, List.of(maisBarato));
            return Optional.of(montarRespostaDetalheProduto(maisBarato, List.of(maisBarato)));
        }

        if (mensagemNorm.contains("mais caro") || mensagemNorm.contains("maior preco")) {
            ProdutoBotDTO maisCaro = emContexto.stream()
                    .filter(p -> p.preco() != null)
                    .max(Comparator.comparing(ProdutoBotDTO::preco))
                    .orElse(emContexto.get(0));
            contextoProdutosPorSessao.put(sessaoId, List.of(maisCaro));
            return Optional.of(montarRespostaDetalheProduto(maisCaro, List.of(maisCaro)));
        }

        if (pareceContraPerguntaDeFiltro(mensagemNorm)) {
            List<String> termosFiltro = extrairTermosFiltro(mensagemNorm);
            if (!termosFiltro.isEmpty()) {
                List<ProdutoBotDTO> filtrados = emContexto.stream()
                        .map(p -> {
                            String desc = catalogoIaService.obterDescricaoProduto(p.id());
                            String alvo = normalizar(
                                    Objects.toString(p.nome(), "") + " " +
                                            Objects.toString(p.categoriaNome(), "") + " " +
                                            Objects.toString(desc, "")
                            );
                            int pontos = 0;
                            for (String termo : termosFiltro) {
                                if (contemPalavraInteira(alvo, termo)) {
                                    pontos += 5;
                                } else if (alvo.contains(termo)) {
                                    pontos += 2;
                                }
                            }
                            return Map.entry(p, pontos);
                        })
                        .filter(e -> e.getValue() > 0)
                        .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                        .map(Map.Entry::getKey)
                        .toList();

                if (!filtrados.isEmpty()) {
                    contextoProdutosPorSessao.put(sessaoId, filtrados);
                    registrarMostrados(sessaoId, filtrados);
                    return Optional.of(montarRespostaDetalheProduto(filtrados.get(0), filtrados));
                }
            }
        }

        return Optional.empty();
    }

    private BotConversaResponse montarRespostaDetalheProduto(ProdutoBotDTO principal, List<ProdutoBotDTO> cards) {
        String desc = catalogoIaService.obterDescricaoProduto(principal.id());
        String precoStr = principal.preco() != null
                ? String.format(Locale.forLanguageTag("pt-BR"), " (R$ %.2f)", principal.preco())
                : "";

        String texto = (desc != null && !desc.isBlank())
                ? "**" + principal.nome() + "**" + precoStr + ": " + desc
                : "Aqui está **" + principal.nome() + "**" + precoStr + ". Toque em \"+ Adicionar\" para incluir no carrinho:";

        return new BotConversaResponse(texto, cards);
    }

    private boolean pareceContraPerguntaDeFiltro(String norm) {
        return norm.startsWith("qual ")
                || norm.startsWith("quais ")
                || norm.startsWith("e qual")
                || norm.startsWith("algum ")
                || norm.startsWith("tem algum")
                || norm.contains("desses")
                || norm.contains("dessas")
                || norm.contains("deles")
                || norm.contains("delas")
                || norm.contains("natural")
                || norm.contains("vegano")
                || norm.contains("lactose")
                || norm.contains("acucar")
                || norm.contains("po")
                || norm.contains("capsula");
    }

    private boolean ehPerguntaSobreItemAtual(String norm) {
        return norm.contains("o que ele tem")
                || norm.contains("o que ela tem")
                || norm.contains("oque ele tem")
                || norm.contains("para que serve")
                || norm.contains("pra que serve")
                || norm.contains("como toma")
                || norm.contains("como tomar")
                || norm.contains("como usa")
                || norm.contains("como usar")
                || norm.contains("como faz")
                || norm.contains("beneficio")
                || norm.contains("composicao")
                || norm.contains("ingredientes")
                || norm.contains("valor")
                || norm.contains("preco")
                || norm.contains("quanto custa");
    }

    private List<String> extrairTermosFiltro(String norm) {
        Set<String> ignorarNoFiltro = Set.of(
                "qual", "quais", "e", "o", "a", "os", "as", "um", "uma",
                "desses", "dessas", "deles", "delas", "entre", "eles", "elas",
                "tem", "algum", "alguma", "mais", "menos", "tipo", "opcao"
        );
        return Arrays.stream(norm.split("\\s+"))
                .map(String::trim)
                .filter(t -> t.length() >= 3 && !ignorarNoFiltro.contains(t))
                .distinct()
                .toList();
    }

    private List<ProdutoBotDTO> buscarPorNomeProduto(String consulta, List<ProdutoBotDTO> lista, int limite) {
        List<String> termos = extrairTermos(consulta);
        if (termos.isEmpty() || lista.isEmpty()) return List.of();

        return lista.stream()
                .map(p -> {
                    String nomeNorm = normalizar(p.nome());
                    int pontos = 0;
                    for (String termo : termos) {
                        if (nomeNorm.equals(termo)) {
                            pontos += 10;
                        } else if (contemPalavraInteira(nomeNorm, termo)) {
                            pontos += termo.length() >= 4 ? 7 : 3;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() >= 7)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limite)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<ProdutoBotDTO> buscarPorDescricaoOuCategoria(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        List<String> termos = extrairTermos(consulta).stream()
                .filter(t -> t.length() >= 4)
                .toList();
        if (termos.isEmpty() || catalogo.isEmpty()) return List.of();

        return catalogo.stream()
                .map(p -> {
                    String desc = catalogoIaService.obterDescricaoProduto(p.id());
                    String alvo = normalizar(Objects.toString(p.categoriaNome(), "") + " " + Objects.toString(desc, ""));
                    int pontos = 0;
                    for (String termo : termos) {
                        if (contemPalavraInteira(alvo, termo)) {
                            pontos += 4;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() >= 4)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limite)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<ProdutoBotDTO> atualizarProdutosDoContexto(List<ProdutoBotDTO> antigos, List<ProdutoBotDTO> catalogoAtual) {
        if (antigos == null || antigos.isEmpty()) return List.of();
        Map<Long, ProdutoBotDTO> porId = catalogoAtual.stream()
                .filter(p -> p.id() != null)
                .collect(Collectors.toMap(ProdutoBotDTO::id, p -> p, (a, b) -> a));
        return antigos.stream()
                .map(p -> p.id() != null ? porId.get(p.id()) : null)
                .filter(Objects::nonNull)
                .toList();
    }

    private String formatarListaNomes(List<ProdutoBotDTO> produtos) {
        List<String> nomes = produtos.stream()
                .map(ProdutoBotDTO::nome)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();

        if (nomes.isEmpty()) return "";
        if (nomes.size() == 1) return nomes.get(0);
        if (nomes.size() == 2) return nomes.get(0) + " e " + nomes.get(1);
        return String.join(", ", nomes.subList(0, nomes.size() - 1)) + " e " + nomes.get(nomes.size() - 1);
    }

    private boolean contemPalavraInteira(String texto, String palavra) {
        if (texto == null || palavra == null || texto.isBlank() || palavra.isBlank()) return false;
        return (" " + texto + " ").contains(" " + palavra + " ");
    }

    private List<String> extrairTermos(String texto) {
        String norm = normalizar(texto);
        if (norm.isBlank()) return List.of();
        return Arrays.stream(norm.split("\\s+"))
                .map(String::trim)
                .filter(t -> t.length() >= 2 && !STOPWORDS.contains(t))
                .distinct()
                .toList();
    }

    private boolean pediuMaisOpcoes(String norm) {
        return norm.contains("outro")
                || norm.contains("outra")
                || norm.contains("mais algum")
                || norm.contains("mais alguma")
                || norm.contains("tem mais")
                || norm.contains("outra opcao");
    }

    private void registrarMostrados(String sessaoId, List<ProdutoBotDTO> produtos) {
        if (produtos == null || produtos.isEmpty()) return;
        Set<Long> set = produtosJaMostradosPorSessao.computeIfAbsent(sessaoId, k -> ConcurrentHashMap.newKeySet());
        for (ProdutoBotDTO p : produtos) {
            if (p.id() != null) set.add(p.id());
        }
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