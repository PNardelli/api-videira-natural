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
            "de", "do", "da", "em", "no", "na", "os", "as", "e",
            "eu", "quero", "saber", "bom", "boa", "posso", "pode", "tomar", "toma",
            "usar", "usa", "preparar", "prepara", "fazer", "faz", "cha", "chá",
            "natural", "naturais", "produto", "produtos", "algum", "alguma",
            "outro", "outra", "outros", "outras", "mais", "indicar", "indica",
            "ajuda", "ajudar", "mostrar", "mostra", "dele", "dela", "deles", "delas",
            "tenha", "ter", "sobre", "voce", "você", "me", "diga", "fale", "algo", "preciso"
    );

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
                    "Como posso ajudar você hoje? Pergunte por um produto, chá, tempero ou objetivo.",
                    List.of()
            );
        }

        String mensagem = resolverContexto(sessaoId, mensagemOriginal);
        String mensagemNorm = normalizar(mensagem);
        boolean pediuOutro = pediuMaisOpcoes(mensagemNorm);

        List<ProdutoBotDTO> catalogo = catalogoIaService.listarProdutosDisponiveis();
        Set<Long> jaMostrados = produtosJaMostradosPorSessao.getOrDefault(sessaoId, Set.of());

        // 1. Nome específico de produto -> vai direto para a info cadastrada no produto + cards
        List<ProdutoBotDTO> porNome = buscarPorNomeProduto(mensagem, catalogo, 6).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porNome.isEmpty()) {
            registrarMostrados(sessaoId, porNome);
            ultimoAssuntoPorSessao.put(sessaoId, porNome.get(0).nome());
            return montarRespostaDiretaProduto(porNome);
        }

        // 2. Mapeamento Palavras-chave -> Produtos cadastrados na tela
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

            List<ProdutoBotDTO> vinculados = idsVinculados.stream()
                    .filter(Objects::nonNull)
                    .map(porId::get)
                    .filter(Objects::nonNull)
                    .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                    .distinct()
                    .limit(6)
                    .toList();

            String respostaManual = conhecimento.getRespostaOficial() != null
                    ? conhecimento.getRespostaOficial().trim()
                    : "";

            // Se o dono escreveu uma resposta própria, respeita ela e anexa os cards vinculados
            if (!respostaManual.isBlank()) {
                registrarMostrados(sessaoId, vinculados);
                if (!vinculados.isEmpty()) {
                    ultimoAssuntoPorSessao.put(sessaoId, vinculados.get(0).nome());
                }
                return new BotConversaResponse(respostaManual, vinculados);
            }

            // Se deixou a resposta em branco, usa automaticamente os produtos vinculados
            if (vinculados.size() == 1) {
                registrarMostrados(sessaoId, vinculados);
                ultimoAssuntoPorSessao.put(sessaoId, vinculados.get(0).nome());
                return montarRespostaDiretaProduto(vinculados);
            }

            if (vinculados.size() >= 2) {
                List<String> nomesOpcoes = vinculados.stream()
                        .map(p -> resumirNomeProduto(p.nome()))
                        .filter(s -> !s.isBlank())
                        .distinct()
                        .toList();

                String listaTexto = nomesOpcoes.size() >= 2
                        ? String.join(", ", nomesOpcoes.subList(0, nomesOpcoes.size() - 1)) + " e " + nomesOpcoes.get(nomesOpcoes.size() - 1)
                        : String.join(", ", nomesOpcoes);

                return new BotConversaResponse(
                        "Para isso temos estas opções: " + listaTexto + ". Qual deles você quer saber sobre?",
                        List.of()
                );
            }
        }

        // 3. Busca automática na descrição/categoria do próprio produto (sem precisar cadastrar nada)
        List<ProdutoBotDTO> porDescricao = buscarPorDescricaoOuCategoria(mensagem, catalogo, 6).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porDescricao.isEmpty()) {
            if (porDescricao.size() == 1) {
                registrarMostrados(sessaoId, porDescricao);
                ultimoAssuntoPorSessao.put(sessaoId, porDescricao.get(0).nome());
                return montarRespostaDiretaProduto(porDescricao);
            }

            List<String> nomesOpcoes = porDescricao.stream()
                    .map(p -> resumirNomeProduto(p.nome()))
                    .filter(s -> !s.isBlank())
                    .distinct()
                    .limit(4)
                    .toList();

            if (nomesOpcoes.size() >= 2) {
                String listaTexto = String.join(", ", nomesOpcoes.subList(0, nomesOpcoes.size() - 1))
                        + " e " + nomesOpcoes.get(nomesOpcoes.size() - 1);
                return new BotConversaResponse(
                        "Encontrei estas opções relacionadas: " + listaTexto + ". Qual deles você quer saber sobre?",
                        List.of()
                );
            }

            registrarMostrados(sessaoId, porDescricao);
            return montarRespostaDiretaProduto(porDescricao);
        }

        if (pediuOutro) {
            return new BotConversaResponse(
                    "No momento não encontrei outras opções diferentes para esse assunto. Quer perguntar por outro produto?",
                    List.of()
            );
        }

        return new BotConversaResponse(MENSAGEM_FALLBACK, List.of());
    }

    private BotConversaResponse montarRespostaDiretaProduto(List<ProdutoBotDTO> produtos) {
        ProdutoBotDTO principal = produtos.get(0);
        String desc = catalogoIaService.obterDescricaoProduto(principal.id());
        String texto = (desc != null && !desc.isBlank())
                ? "**" + principal.nome() + "**: " + desc
                : "Aqui está **" + principal.nome() + "**. Toque em \"+ Adicionar\" para incluir no carrinho:";
        return new BotConversaResponse(texto, produtos);
    }

    private String resumirNomeProduto(String nome) {
        if (nome == null || nome.isBlank()) return "";
        String[] partes = nome.trim().split("\\s+");
        if (partes.length >= 2 && (partes[0].equalsIgnoreCase("WHEY") || partes[0].equalsIgnoreCase("MACA") || partes[0].equalsIgnoreCase("CHA") || partes[0].equalsIgnoreCase("CHÁ"))) {
            return partes[0] + " " + partes[1];
        }
        return partes[0];
    }

    private List<ProdutoBotDTO> buscarPorNomeProduto(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        List<String> termos = extrairTermos(consulta);
        if (termos.isEmpty() || catalogo.isEmpty()) return List.of();

        return catalogo.stream()
                .map(p -> {
                    String nomeNorm = normalizar(p.nome());
                    int pontos = 0;
                    for (String termo : termos) {
                        if (nomeNorm.equals(termo)) {
                            pontos += 10;
                        } else if (nomeNorm.contains(termo)) {
                            pontos += termo.length() >= 4 ? 6 : 2;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() > 0)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limite)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<ProdutoBotDTO> buscarPorDescricaoOuCategoria(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        List<String> termos = extrairTermos(consulta);
        if (termos.isEmpty() || catalogo.isEmpty()) return List.of();

        return catalogo.stream()
                .map(p -> {
                    String desc = catalogoIaService.obterDescricaoProduto(p.id());
                    String alvo = normalizar(Objects.toString(p.categoriaNome(), "") + " " + Objects.toString(desc, ""));
                    int pontos = 0;
                    for (String termo : termos) {
                        if (alvo.contains(termo)) {
                            pontos += termo.length() >= 4 ? 3 : 1;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() > 0)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limite)
                .map(Map.Entry::getKey)
                .toList();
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

    private String resolverContexto(String sessaoId, String mensagem) {
        String norm = normalizar(mensagem);
        boolean pareceContinuacao = norm.startsWith("e ")
                || norm.equals("para que serve")
                || norm.equals("e para que serve")
                || norm.startsWith("como usa")
                || norm.startsWith("como toma")
                || norm.startsWith("como tomar")
                || norm.startsWith("como faz")
                || norm.startsWith("como fazer")
                || norm.startsWith("qual o valor")
                || norm.startsWith("quanto custa")
                || pediuMaisOpcoes(norm);

        String ultimoAssunto = ultimoAssuntoPorSessao.get(sessaoId);
        if (pareceContinuacao && ultimoAssunto != null && !ultimoAssunto.isBlank()) {
            return ultimoAssunto + " " + mensagem;
        }
        return mensagem;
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