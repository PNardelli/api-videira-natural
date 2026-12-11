package com.api.agenteIA.business;

import com.api.agenteIA.dto.BotConversaRequest;
import com.api.agenteIA.dto.BotConversaResponse;
import com.api.agenteIA.dto.ItemCarrinhoBotDTO;
import com.api.agenteIA.dto.ProdutoBotDTO;
import com.api.agenteIA.entity.ConhecimentoBot;
import com.api.entity.HorarioLoja;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class VideiraBotService {

    private static final String MENSAGEM_FALLBACK =
            "Opa, ainda sou uma IA aprendendo e não consegui captar direitinho o que você quis dizer 😅\n\n"
                    + "Me diz de um jeito mais simples o que você precisa, tipo:\n"
                    + "• *\"tem chá de camomila?\"* ou *\"mostra o que tem de suplemento\"*\n"
                    + "• *\"quero 200g de albumina e 1 unidade de...\"*\n"
                    + "• *\"ver meu pedido\"*, *\"limpar carrinho\"* ou *\"que horas vocês abrem?\"*\n"
                    + "• ou é só falar *\"quero atendente\"* que eu te passo no WhatsApp!";

    private static final ZoneId FUSO_LOJA = ZoneId.of("America/Recife");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final BigDecimal PEDIDO_MINIMO_LOJA = new BigDecimal("10.00");

    private static final Set<String> SAUDACOES_BASICAS = Set.of(
            "oi", "ola", "oie", "opa",
            "bom dia", "boa tarde", "boa noite"
    );

    private static final Set<String> AGRADECIMENTOS_BASICOS = Set.of(
            "obrigado", "obrigada", "obg", "obgd", "obgda",
            "muito obrigado", "muito obrigada",
            "valeu", "vlw", "muito valeu",
            "agradeco", "agradecido", "agradecida",
            "gratidao", "grato", "grata",
            "brigadao", "brigado", "brigada",
            "show", "show de bola", "top", "perfeito", "maravilha", "tmj"
    );

    private static final Set<String> GATILHOS_DIRETOS_HUMANO = Set.of(
            "humano", "atendente", "atendimento", "atendimento humano",
            "vendedor", "vendedora", "gerente", "dono", "dona", "proprietario",
            "loja", "equipe", "suporte", "suporte humano",
            "whatsapp", "whats", "zap", "zapzap", "wpp",
            "telefone", "contato", "numero", "falar com alguem",
            "pessoa", "pessoa real", "transfere", "me transfere"
    );

    private static final Pattern PADRAO_TRANSBORDO_HUMANO = Pattern.compile(
            ".*\\b(" +
                    "(falar|conversar|tratar|atender|atendimento|passar|transferir|transfere|chamar|cham[ae]|direcionar|encaminhar)" +
                    "\\s+(com\\s+|para\\s+|pra\\s+|pro\\s+|a\\s+|o\\s+|no\\s+|na\\s+|pelo\\s+|pela\\s+)?" +
                    "(um\\s+|uma\\s+|o\\s+|a\\s+)?" +
                    "(humano|pessoa|pessoa\\s+real|atendente|vendedor(?:a)?|loja|dono|dona|proprietario(?:a)?|responsavel|gerente|equipe|alguem|gente|suporte|whatsapp|whats|zap|wpp|telefone|direto)" +
                    "|" +
                    "(nao\\s+quero|nao\\s+gostaria|chega\\s+de|para\\s+de|parar\\s+de|sair\\s+d[oa]|dispenso|sem)" +
                    "\\s+(falar\\s+com\\s+|conversar\\s+com\\s+|atendimento\\s+(?:de\\s+|com\\s+)?)?" +
                    "(a\\s+|o\\s+|essa\\s+|esse\\s+)?" +
                    "(ia|inteligencia\\s+artificial|robo|bot|videirinha|maquina|automatico|virtual)" +
                    "|" +
                    "(quero|preciso|prefiro|gostaria|pode\\s+me\\s+passar|me\\s+passa|qual\\s+(?:e\\s+)?o)\\s+(?:o\\s+|de\\s+|do\\s+|da\\s+)?" +
                    "(whatsapp|whats|zap|zapzap|wpp|telefone|contato|numero\\s+da\\s+loja|atendimento\\s+humano)" +
                    "|" +
                    "(whatsapp|whats|zap|wpp)\\s+(?:da\\s+|do\\s+)?(videira|loja|voces)" +
                    ")\\b.*"
    );

    private static final Pattern PADRAO_ITEM_PEDIDO = Pattern.compile(
            "(?:^|\\b)(\\d+(?:[.,]\\d+)?)\\s*(kg|kilos?|quilos?|g|gr|gramas?|un|unid(?:ade|ades)?|potes?|pacotes?|caixas?|pct)?\\s*(?:de\\s+|do\\s+|da\\s+|dos\\s+|das\\s+)?([a-z0-9\\s]{2,50})$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, String> NUMEROS_EXTENSO = Map.ofEntries(
            Map.entry("um", "1"),
            Map.entry("uma", "1"),
            Map.entry("dois", "2"),
            Map.entry("duas", "2"),
            Map.entry("tres", "3"),
            Map.entry("quatro", "4"),
            Map.entry("cinco", "5"),
            Map.entry("seis", "6"),
            Map.entry("sete", "7"),
            Map.entry("oito", "8"),
            Map.entry("nove", "9"),
            Map.entry("dez", "10")
    );

    private static final Map<String, List<String>> DICAS_CROSS_SELL = Map.of(
            "suplement", List.of("cha", "mel", "propolis", "castanha"),
            "whey", List.of("creatina", "aveia", "pasta de amendoim"),
            "creatina", List.of("whey", "pre treino", "magnesio"),
            "cha", List.of("mel", "propolis", "gengibre"),
            "petisco", List.of("castanha", "mix", "semente")
    );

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
            "ando", "muito", "pouco", "hoje", "agora", "desses", "dessas", "entre",
            "adiciona", "adicionar", "coloca", "colocar", "bota", "botar", "manda", "mandar",
            "pegar", "comprar", "todos", "todas", "todo", "toda", "tudo", "sabor", "sabores",
            "opcao", "opcoes", "variedade", "variedades", "tipos", "tipo", "lista", "listar", "ver",
            "diferenca", "diferencas", "comparar", "comparacao", "categoria", "categorias"
    );

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${videira.whatsapp.numero:5581999999999}")
    private String whatsappNumeroLoja;

    private final CatalogoIaService catalogoIaService;
    private final ConhecimentoIaService conhecimentoIaService;
    private final ObjectMapper objectMapper = new ObjectMapper();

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

        String primeiroNomeCliente = extrairPrimeiroNome(request);
        BigDecimal subtotalAnterior = extrairSubtotalAtual(request);

        if (mensagemOriginal.isBlank()) {
            String prefixo = primeiroNomeCliente.isBlank() ? "" : ", **" + primeiroNomeCliente + "**";
            return new BotConversaResponse(
                    "Como posso ajudar você hoje" + prefixo + "? Pergunte por um produto, categoria ou mande sua lista de pedido!",
                    List.of()
            );
        }

        String mensagemNorm = normalizar(mensagemOriginal);

        // 0. TRANSBORDO PARA ATENDIMENTO HUMANO / WHATSAPP DA LOJA
        Optional<BotConversaResponse> respostaHumano = tentarTransferirAtendimentoHumano(mensagemNorm, primeiroNomeCliente);
        if (respostaHumano.isPresent()) {
            return respostaHumano.get();
        }

        // 0.1. SAUDAÇÕES BÁSICAS OU PERGUNTAS SOBRE HORÁRIO / SE A LOJA ESTÁ ABERTA OU FECHADA
        Optional<BotConversaResponse> respostaSaudacaoOuHorario = tentarResponderSaudacaoOuHorario(mensagemNorm, primeiroNomeCliente);
        if (respostaSaudacaoOuHorario.isPresent()) {
            return respostaSaudacaoOuHorario.get();
        }

        // 0.2. AGRADECIMENTOS
        Optional<BotConversaResponse> respostaAgradecimento = tentarResponderAgradecimento(mensagemNorm, primeiroNomeCliente);
        if (respostaAgradecimento.isPresent()) {
            return respostaAgradecimento.get();
        }

        boolean pediuOutro = pediuMaisOpcoes(mensagemNorm);

        List<ProdutoBotDTO> catalogo = catalogoIaService.listarProdutosDisponiveis();
        Set<Long> jaMostrados = produtosJaMostradosPorSessao.getOrDefault(sessaoId, Set.of());
        List<ProdutoBotDTO> emContexto = atualizarProdutosDoContexto(
                contextoProdutosPorSessao.getOrDefault(sessaoId, List.of()),
                catalogo
        );

        // 0.3. PEDIDO NATURAL / LISTA COM QUANTIDADES + PEDIDO MÍNIMO R$ 10,00 + CROSS-SELL
        Optional<BotConversaResponse> pedidoPorLista = tentarProcessarPedidoLista(
                sessaoId, mensagemOriginal, mensagemNorm, catalogo, emContexto, subtotalAnterior
        );
        if (pedidoPorLista.isPresent()) {
            return pedidoPorLista.get();
        }

        // 0.4. CONHECIMENTO APROVADO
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
                return montarRespostaDetalheProduto(vinculados.get(0), vinculados, catalogo);
            }

            if (vinculados.size() >= 2) {
                String nomes = formatarListaNomes(vinculados);
                return new BotConversaResponse(
                        "Aqui está " + nomes + ". Qual você quer saber mais ou deseja adicionar ao pedido?",
                        vinculados
                );
            }
        }

        // 0.5. PERGUNTAS COMPARATIVAS
        if (ehPerguntaComparativa(mensagemNorm)) {
            Optional<BotConversaResponse> comparacao = tentarResolverComparacao(
                    sessaoId, mensagemOriginal, mensagemNorm, catalogo, emContexto
            );
            if (comparacao.isPresent()) {
                return comparacao.get();
            }
        }

        // 0.6. LISTAGEM AMPLA DE SABORES / TODAS AS OPÇÕES
        if (pediuTodosSaboresOuOpcoes(mensagemNorm)) {
            Optional<BotConversaResponse> todosItens = tentarListarTodasOpcoes(
                    sessaoId, mensagemOriginal, mensagemNorm, catalogo, emContexto
            );
            if (todosItens.isPresent()) {
                return todosItens.get();
            }
        }

        // 1. CONTRA-RESPOSTA SOBRE OS PRODUTOS ATIVOS NA CONVERSA ATUAL
        if (!emContexto.isEmpty()) {
            Optional<BotConversaResponse> contraResposta = tentarResolverContraResposta(
                    sessaoId, mensagemNorm, emContexto, jaMostrados, pediuOutro, catalogo
            );
            if (contraResposta.isPresent()) {
                return contraResposta.get();
            }
        }

        // 2. BUSCA POR CATEGORIA EXATA, PARCIAL OU COM ERRO LEVE DE DIGITAÇÃO
        List<ProdutoBotDTO> porCategoria = buscarPorCategoria(mensagemOriginal, catalogo, 12).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porCategoria.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, porCategoria);
            registrarMostrados(sessaoId, porCategoria);

            String nomes = formatarListaNomes(porCategoria);
            String rascunho = "Encontrei na categoria **" + porCategoria.get(0).categoriaNome()
                    + "**: " + nomes + ". Quer saber mais sobre algum deles ou adicionar ao pedido?";

            String idsStr = porCategoria.stream()
                    .map(ProdutoBotDTO::id)
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .distinct()
                    .collect(Collectors.joining(","));

            conhecimentoIaService.registrarPerguntaPendente(mensagemOriginal, rascunho, idsStr);

            return new BotConversaResponse(rascunho, porCategoria);
        }

        // 3. NOME ESPECÍFICO DE PRODUTO NO CATÁLOGO (INCLUINDO DIGITAÇÃO APROXIMADA)
        List<ProdutoBotDTO> porNome = buscarPorNomeProduto(mensagemOriginal, catalogo, 10).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porNome.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, porNome);
            registrarMostrados(sessaoId, porNome);
            return montarRespostaDetalheProduto(porNome.get(0), porNome, catalogo);
        }

        // 4. BUSCA POR DESCRIÇÃO / CATEGORIA (PALAVRA INTEIRA OU ERRO LEVE)
        List<ProdutoBotDTO> porDescricao = buscarPorDescricaoOuCategoria(mensagemOriginal, catalogo, 8).stream()
                .filter(p -> !pediuOutro || p.id() == null || !jaMostrados.contains(p.id()))
                .toList();

        if (!porDescricao.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, porDescricao);
            registrarMostrados(sessaoId, porDescricao);

            if (porDescricao.size() == 1) {
                return montarRespostaDetalheProduto(porDescricao.get(0), porDescricao, catalogo);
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

        String fallbackComNome = primeiroNomeCliente.isBlank()
                ? MENSAGEM_FALLBACK
                : MENSAGEM_FALLBACK.replaceFirst("Opa,", "Opa, **" + primeiroNomeCliente + "**,");

        registrarPendenteSeRelevante(mensagemOriginal, mensagemNorm);
        return new BotConversaResponse(fallbackComNome, List.of());
    }

    private String extrairPrimeiroNome(BotConversaRequest request) {
        if (request == null) return "";
        try {
            String nome = request.clienteNome();
            if (nome != null && !nome.isBlank()) {
                return nome.trim().split("\\s+")[0];
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private BigDecimal extrairSubtotalAtual(BotConversaRequest request) {
        if (request == null) return BigDecimal.ZERO;
        try {
            BigDecimal sub = BigDecimal.valueOf(request.subtotalAtual());
            if (sub != null && sub.compareTo(BigDecimal.ZERO) > 0) {
                return sub;
            }
        } catch (Exception ignored) {
        }
        return BigDecimal.ZERO;
    }

    // =========================================================================
    // TRANSBORDO PARA WHATSAPP / ATENDIMENTO HUMANO DA VIDEIRA NATURAL
    // =========================================================================
    private Optional<BotConversaResponse> tentarTransferirAtendimentoHumano(String mensagemNorm, String primeiroNome) {
        if (mensagemNorm.isBlank() || mensagemNorm.length() > 140) {
            return Optional.empty();
        }

        boolean querHumano = GATILHOS_DIRETOS_HUMANO.contains(mensagemNorm)
                || PADRAO_TRANSBORDO_HUMANO.matcher(mensagemNorm).matches();

        if (!querHumano) {
            return Optional.empty();
        }

        String linkWhatsApp = montarLinkWhatsAppLoja(primeiroNome);
        String chamadaNome = primeiroNome.isBlank() ? "" : ", **" + primeiroNome + "**";

        String texto = "Sem problemas" + chamadaNome + "! 💚 Vou te direcionar para falar diretamente com a equipe da **Videira Natural** no WhatsApp.\n\n"
                + "👉 [Clique aqui para falar no WhatsApp da Videira](" + linkWhatsApp + ")\n\n"
                + "Se preferir copiar o link: " + linkWhatsApp;

        return Optional.of(new BotConversaResponse(texto, List.of()));
    }

    private String montarLinkWhatsAppLoja(String primeiroNome) {
        String digitos = whatsappNumeroLoja != null ? whatsappNumeroLoja.replaceAll("\\D", "") : "";
        if (digitos.isBlank()) {
            digitos = "5581999999999";
        } else if (!digitos.startsWith("55") && digitos.length() <= 11) {
            digitos = "55" + digitos;
        }

        String saudacaoWpp = (primeiroNome != null && !primeiroNome.isBlank())
                ? "Olá! Aqui é " + primeiroNome + ", vim pelo chat da Videira Natural e gostaria de atendimento."
                : "Olá! Vim pelo chat da Videira Natural e gostaria de atendimento.";

        String mensagemInicial = URLEncoder.encode(saudacaoWpp, StandardCharsets.UTF_8)
                .replace("+", "%20");

        return "https://wa.me/" + digitos + "?text=" + mensagemInicial;
    }

    // =========================================================================
    // AGRADECIMENTOS
    // =========================================================================
    private Optional<BotConversaResponse> tentarResponderAgradecimento(String mensagemNorm, String primeiroNome) {
        if (mensagemNorm.isBlank() || mensagemNorm.length() > 60) {
            return Optional.empty();
        }

        boolean ehAgradecimento = AGRADECIMENTOS_BASICOS.contains(mensagemNorm)
                || mensagemNorm.matches("^(muito\\s+)?(obrigad[oa]|valeu|vlw|agradec[oa]|grat[oa]|brigad[oa]|brigadao)(\\s+(videirinha|bot|pela ajuda|pelo atendimento|mesmo|demais|viu))?$");

        if (!ehAgradecimento) {
            return Optional.empty();
        }

        String chamadaNome = primeiroNome.isBlank() ? "" : ", **" + primeiroNome + "**";

        String texto = "Por nada" + chamadaNome + "! Fico muito feliz em ajudar 😊💚\n\n"
                + "Se precisar de mais algum produto, tirar dúvidas ou finalizar seu pedido na **Videira Natural**, é só me chamar!";

        return Optional.of(new BotConversaResponse(texto, List.of()));
    }

    // =========================================================================
    // SAUDAÇÕES + HORÁRIO DE FUNCIONAMENTO E FLAG MANUAL (tb_horario_loja)
    // =========================================================================
    private Optional<BotConversaResponse> tentarResponderSaudacaoOuHorario(String mensagemNorm, String primeiroNome) {
        if (mensagemNorm.isBlank()) {
            return Optional.empty();
        }

        boolean ehSaudacao = SAUDACOES_BASICAS.contains(mensagemNorm)
                || mensagemNorm.matches("^(oi+|ola+|bom dia|boa tarde|boa noite)(\\s+(videirinha|bot|tudo bem|como vai|beleza))?$");

        boolean perguntouHorarioOuStatus = ehPerguntaHorarioOuFuncionamento(mensagemNorm);

        if (!ehSaudacao && !perguntouHorarioOuStatus) {
            return Optional.empty();
        }

        LocalDateTime agora = LocalDateTime.now(FUSO_LOJA);
        String saudacaoPorHora = obterSaudacaoPorHora(agora.toLocalTime());
        String chamadaNome = primeiroNome.isBlank() ? "" : ", **" + primeiroNome + "**";
        StatusFuncionamentoLoja status = consultarStatusHorarioLoja(agora);

        String blocoHorarios = status.resumoHorarios().isBlank()
                ? ""
                : "\n\n**Horário de funcionamento semanal:**\n" + status.resumoHorarios();

        String texto;
        if (status.aberta()) {
            String intro = ehSaudacao
                    ? saudacaoPorHora + chamadaNome + "! Eu sou a **Videirinha**, assistente da **Videira Natural** (Av. Gen. Mac Arthur, 475 - Imbiribeira, Recife).\n\n"
                    : "";

            texto = intro
                    + "Estamos **abertos agora**!"
                    + (status.horarioHoje().isBlank() ? "" : " Hoje funcionamos de **" + status.horarioHoje() + "**.")
                    + blocoHorarios
                    + "\n\nVocê já pode tirar dúvidas sobre produtos ou mandar sua lista de pedido por aqui (ex.: `200g de albumina e 1 creatina`).";
        } else {
            String intro = ehSaudacao
                    ? saudacaoPorHora + chamadaNome + "! Eu sou a **Videirinha**, assistente da **Videira Natural**.\n\n"
                    : "";

            String avisoFechado = status.fechadoManual()
                    ? "No momento a loja está **fechada temporariamente**"
                    : "No momento estamos **fechados**";

            texto = intro
                    + avisoFechado
                    + ", mas **você pode fazer seus pedidos normalmente por aqui ou pelo app a qualquer hora**! "
                    + "A **retirada na loja ou entrega** acontece no **próximo dia útil**."
                    + blocoHorarios
                    + "\n\nComo posso te ajudar hoje?";
        }

        return Optional.of(new BotConversaResponse(texto, List.of()));
    }

    private boolean ehPerguntaHorarioOuFuncionamento(String norm) {
        if (norm.length() > 90) return false;

        boolean citaHorario = norm.contains("horario")
                || norm.contains("funcionamento")
                || norm.contains("que horas")
                || norm.contains("qual hora");

        boolean citaAbertoFechado = norm.matches(".*\\b(esta|ta|estao|tao|fica|abre|abrem|aberto|aberta|fecha|fecham|fechado|fechada|funciona|funcionam)\\b.*")
                && (norm.contains("loja")
                || norm.contains("hoje")
                || norm.contains("agora")
                || norm.contains("amanha")
                || norm.contains("sabado")
                || norm.contains("domingo")
                || norm.contains("segunda")
                || norm.contains("terca")
                || norm.contains("quarta")
                || norm.contains("quinta")
                || norm.contains("sexta")
                || norm.contains("voces")
                || norm.matches("^(esta|ta|estao|tao)\\s+(aberto|aberta|fechado|fechada)\\??$"));

        return citaHorario || citaAbertoFechado;
    }

    private StatusFuncionamentoLoja consultarStatusHorarioLoja(LocalDateTime agora) {
        try {
            HorarioLoja config = entityManager.find(HorarioLoja.class, 1L);
            if (config == null) {
                return statusFallback(agora);
            }

            List<DiaHorarioItem> dias = parseHorariosJson(config.getHorariosJson());
            String resumo = montarResumoHorarios(dias);
            String chaveDiaAtual = mapearDiaSemana(agora.getDayOfWeek());
            String horarioHoje = "";

            DiaHorarioItem diaHoje = dias.stream()
                    .filter(d -> chaveDiaAtual.equalsIgnoreCase(d.dia()))
                    .findFirst()
                    .orElse(null);

            if (diaHoje != null && Boolean.TRUE.equals(diaHoje.habilitado())
                    && diaHoje.abre() != null && diaHoje.fecha() != null) {
                horarioHoje = diaHoje.abre().trim() + " às " + diaHoje.fecha().trim();
            }

            if (Boolean.TRUE.equals(config.getFechadoManual())) {
                return new StatusFuncionamentoLoja(false, true, horarioHoje, resumo);
            }

            if (diaHoje == null || !Boolean.TRUE.equals(diaHoje.habilitado())
                    || diaHoje.abre() == null || diaHoje.fecha() == null) {
                return new StatusFuncionamentoLoja(false, false, "", resumo);
            }

            LocalTime horaAtual = agora.toLocalTime();
            LocalTime abre = LocalTime.parse(diaHoje.abre().trim(), FORMATO_HORA);
            LocalTime fecha = LocalTime.parse(diaHoje.fecha().trim(), FORMATO_HORA);
            boolean abertaAgora = !horaAtual.isBefore(abre) && horaAtual.isBefore(fecha);

            return new StatusFuncionamentoLoja(abertaAgora, false, horarioHoje, resumo);
        } catch (Exception e) {
            return statusFallback(agora);
        }
    }

    private List<DiaHorarioItem> parseHorariosJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<DiaHorarioItem>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String montarResumoHorarios(List<DiaHorarioItem> dias) {
        if (dias == null || dias.isEmpty()) {
            return "";
        }
        return dias.stream()
                .map(d -> {
                    String nomeDia = (d.label() != null && !d.label().isBlank()) ? d.label() : d.dia();
                    if (Boolean.TRUE.equals(d.habilitado()) && d.abre() != null && d.fecha() != null) {
                        return "• " + nomeDia + ": " + d.abre() + " às " + d.fecha();
                    }
                    return "• " + nomeDia + ": Fechado";
                })
                .collect(Collectors.joining("\n"));
    }

    private String mapearDiaSemana(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> "SEGUNDA";
            case TUESDAY -> "TERCA";
            case WEDNESDAY -> "QUARTA";
            case THURSDAY -> "QUINTA";
            case FRIDAY -> "SEXTA";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        };
    }

    private StatusFuncionamentoLoja statusFallback(LocalDateTime agora) {
        DayOfWeek dia = agora.getDayOfWeek();
        LocalTime hora = agora.toLocalTime();
        boolean aberta;
        String horarioHoje;
        if (dia == DayOfWeek.SUNDAY) {
            aberta = false;
            horarioHoje = "";
        } else if (dia == DayOfWeek.SATURDAY) {
            aberta = !hora.isBefore(LocalTime.of(8, 0)) && hora.isBefore(LocalTime.of(13, 0));
            horarioHoje = "08:00 às 13:00";
        } else {
            aberta = !hora.isBefore(LocalTime.of(8, 0)) && hora.isBefore(LocalTime.of(18, 0));
            horarioHoje = "08:00 às 18:00";
        }
        return new StatusFuncionamentoLoja(aberta, false, horarioHoje, "");
    }

    private String obterSaudacaoPorHora(LocalTime hora) {
        if (hora.isBefore(LocalTime.NOON)) {
            return "Bom dia";
        }
        if (hora.isBefore(LocalTime.of(18, 0))) {
            return "Boa tarde";
        }
        return "Boa noite";
    }

    private record DiaHorarioItem(
            String dia,
            String label,
            Boolean habilitado,
            String abre,
            String fecha
    ) {}

    private record StatusFuncionamentoLoja(
            boolean aberta,
            boolean fechadoManual,
            String horarioHoje,
            String resumoHorarios
    ) {}

    // =========================================================================
    // BUSCA DIRETA POR CATEGORIA (COM TOLERÂNCIA A ERROS LEVES DE DIGITAÇÃO)
    // =========================================================================
    private List<ProdutoBotDTO> buscarPorCategoria(String consulta, List<ProdutoBotDTO> catalogo, int limite) {
        List<String> termos = extrairTermos(consulta);
        if (termos.isEmpty() || catalogo.isEmpty()) return List.of();

        return catalogo.stream()
                .map(p -> {
                    String catNorm = normalizar(p.categoriaNome());
                    if (catNorm.isBlank()) return Map.entry(p, 0);

                    int pontos = 0;
                    for (String termo : termos) {
                        if (termo.length() < 3) continue;
                        if (catNorm.equals(termo)) {
                            pontos += 12;
                        } else if (contemPalavraInteira(catNorm, termo)) {
                            pontos += 9;
                        } else if (catNorm.contains(termo)) {
                            pontos += 6;
                        } else if (correspondeAproximado(catNorm, termo)) {
                            pontos += 6;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() >= 6)
                .sorted((a, b) -> {
                    int cmp = Integer.compare(b.getValue(), a.getValue());
                    if (cmp != 0) return cmp;
                    return Objects.toString(a.getKey().nome(), "")
                            .compareToIgnoreCase(Objects.toString(b.getKey().nome(), ""));
                })
                .limit(limite)
                .map(Map.Entry::getKey)
                .toList();
    }

    // =========================================================================
    // COMPARAÇÃO DE PRODUTOS + RASCUNHO PARA APROVAÇÃO
    // =========================================================================
    private boolean ehPerguntaComparativa(String norm) {
        return norm.contains("diferenca")
                || norm.contains("compar")
                || norm.contains("melhor entre")
                || norm.matches(".*\\b\\d+\\s+(e|para o|x|vs)\\s+\\d+\\b.*");
    }

    private Optional<BotConversaResponse> tentarResolverComparacao(
            String sessaoId,
            String mensagemOriginal,
            String mensagemNorm,
            List<ProdutoBotDTO> catalogo,
            List<ProdutoBotDTO> emContexto
    ) {
        List<String> termos = extrairTermos(mensagemOriginal);
        List<ProdutoBotDTO> encontrados = buscarCandidatosComparacao(termos, catalogo);

        if (encontrados.isEmpty() && !emContexto.isEmpty()) {
            encontrados = emContexto;
        }

        if (encontrados.isEmpty()) {
            registrarPendenteSeRelevante(mensagemOriginal, mensagemNorm);
            return Optional.empty();
        }

        contextoProdutosPorSessao.put(sessaoId, encontrados);
        registrarMostrados(sessaoId, encontrados);

        String respostaSugerida = montarTextoComparacao(mensagemNorm, termos, encontrados);
        String produtoIds = encontrados.stream()
                .map(ProdutoBotDTO::id)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .distinct()
                .collect(Collectors.joining(","));

        conhecimentoIaService.registrarPerguntaPendente(mensagemOriginal, respostaSugerida, produtoIds);

        return Optional.of(new BotConversaResponse(respostaSugerida, encontrados));
    }

    private List<ProdutoBotDTO> buscarCandidatosComparacao(List<String> termos, List<ProdutoBotDTO> catalogo) {
        if (termos.isEmpty() || catalogo.isEmpty()) return List.of();

        return catalogo.stream()
                .map(p -> {
                    String nomeNorm = normalizar(p.nome());
                    String catNorm = normalizar(p.categoriaNome());
                    String desc = catalogoIaService.obterDescricaoProduto(p.id());
                    String alvo = nomeNorm + " " + catNorm + " " + normalizar(desc);
                    int pontos = 0;

                    for (String termo : termos) {
                        if (termo.matches("\\d+")) {
                            if (contemPalavraInteira(nomeNorm, termo)) {
                                pontos += 8;
                            }
                        } else if (contemPalavraInteira(nomeNorm, termo) || correspondeAproximado(nomeNorm, termo)) {
                            pontos += 10;
                        } else if (contemPalavraInteira(catNorm, termo) || correspondeAproximado(catNorm, termo)) {
                            pontos += 7;
                        } else if (nomeNorm.contains(termo)) {
                            pontos += 5;
                        } else if (contemPalavraInteira(alvo, termo) || correspondeAproximado(alvo, termo)) {
                            pontos += 2;
                        }
                    }
                    return Map.entry(p, pontos);
                })
                .filter(e -> e.getValue() >= 5)
                .sorted((a, b) -> {
                    int cmp = Integer.compare(b.getValue(), a.getValue());
                    if (cmp != 0) return cmp;
                    return Objects.toString(a.getKey().nome(), "")
                            .compareToIgnoreCase(Objects.toString(b.getKey().nome(), ""));
                })
                .limit(6)
                .map(Map.Entry::getKey)
                .toList();
    }

    private String montarTextoComparacao(
            String mensagemNorm,
            List<String> termos,
            List<ProdutoBotDTO> encontrados
    ) {
        StringBuilder sb = new StringBuilder();

        if (mensagemNorm.contains("propolis") && (mensagemNorm.contains("30") || mensagemNorm.contains("70"))) {
            sb.append("Nos extratos de própolis, a principal diferença entre as versões **30** e **70** está na **concentração/intensidade**, além do preço e da disponibilidade atual na loja:\n\n");
        } else {
            String rotuloTermos = termos.isEmpty() ? "" : " sobre **" + String.join(", ", termos) + "**";
            sb.append("Encontrei estes itens no catálogo").append(rotuloTermos).append(":\n\n");
        }

        for (ProdutoBotDTO p : encontrados) {
            String preco = p.preco() != null
                    ? String.format(Locale.forLanguageTag("pt-BR"), "R$ %.2f", p.preco())
                    : "Consulte";
            String disp = (p.estoque() != null && p.estoque() > 0) ? "Disponível" : "Indisponível no momento";
            String desc = catalogoIaService.obterDescricaoProduto(p.id());

            sb.append("• **").append(p.nome()).append("** — **").append(preco).append("** (").append(disp).append(")\n");
            if (desc != null && !desc.isBlank()) {
                sb.append("  ").append(desc.trim()).append("\n");
            }
        }

        sb.append("\nConfira sempre a orientação do rótulo do fabricante e, se quiser adicionar algum disponível ao pedido, é só me falar!");
        return sb.toString().trim();
    }

    // =========================================================================
    // LISTAGEM COMPLETA DE SABORES / OPÇÕES
    // =========================================================================
    private boolean pediuTodosSaboresOuOpcoes(String norm) {
        return norm.contains("sabor")
                || norm.contains("todos os ")
                || norm.contains("todas as ")
                || norm.contains("mostra tudo")
                || norm.contains("mostrar tudo")
                || norm.contains("ver tudo")
                || norm.contains("ver todos")
                || norm.contains("ver todas")
                || norm.contains("quais tipos")
                || norm.contains("todas opcoes")
                || norm.contains("todas as opcoes")
                || norm.startsWith("quais ");
    }

    private Optional<BotConversaResponse> tentarListarTodasOpcoes(
            String sessaoId,
            String mensagemOriginal,
            String mensagemNorm,
            List<ProdutoBotDTO> catalogo,
            List<ProdutoBotDTO> emContexto
    ) {
        List<String> termos = extrairTermos(mensagemOriginal);
        List<ProdutoBotDTO> encontrados;

        if (!termos.isEmpty()) {
            encontrados = catalogo.stream()
                    .map(p -> {
                        String nomeNorm = normalizar(p.nome());
                        String catNorm = normalizar(p.categoriaNome());
                        int pontos = 0;
                        for (String termo : termos) {
                            if (contemPalavraInteira(nomeNorm, termo) || correspondeAproximado(nomeNorm, termo)) {
                                pontos += 10;
                            } else if (contemPalavraInteira(catNorm, termo) || correspondeAproximado(catNorm, termo)) {
                                pontos += 8;
                            } else if (nomeNorm.contains(termo)) {
                                pontos += 6;
                            } else if (catNorm.contains(termo)) {
                                pontos += 5;
                            }
                        }
                        return Map.entry(p, pontos);
                    })
                    .filter(e -> e.getValue() > 0)
                    .sorted((a, b) -> {
                        int cmp = Integer.compare(b.getValue(), a.getValue());
                        if (cmp != 0) return cmp;
                        return Objects.toString(a.getKey().nome(), "")
                                .compareToIgnoreCase(Objects.toString(b.getKey().nome(), ""));
                    })
                    .limit(30)
                    .map(Map.Entry::getKey)
                    .toList();
        } else if (!emContexto.isEmpty()) {
            encontrados = emContexto;
        } else {
            return Optional.empty();
        }

        if (encontrados.isEmpty()) {
            return Optional.empty();
        }

        contextoProdutosPorSessao.put(sessaoId, encontrados);
        registrarMostrados(sessaoId, encontrados);

        String linhas = encontrados.stream()
                .map(p -> {
                    String preco = p.preco() != null
                            ? String.format(Locale.forLanguageTag("pt-BR"), " — **R$ %.2f**", p.preco())
                            : "";
                    String status = (p.estoque() != null && p.estoque() <= 0) ? " *(indisponível)*" : "";
                    return "• **" + p.nome() + "**" + preco + status;
                })
                .collect(Collectors.joining("\n"));

        String resposta = "Encontrei **" + encontrados.size() + "** "
                + (encontrados.size() == 1 ? "opção" : "opções")
                + " no catálogo:\n\n" + linhas
                + "\n\nVocê pode clicar em **+ Adicionar** ou me pedir direto pelo nome!";

        return Optional.of(new BotConversaResponse(resposta, encontrados));
    }

    // =========================================================================
    // PEDIDO NATURAL / LISTA + PEDIDO MÍNIMO (R$ 10,00) + VENDA CRUZADA
    // =========================================================================
    private String converterNumerosPorExtenso(String textoNorm) {
        if (textoNorm == null || textoNorm.isBlank()) return "";

        String resultado = textoNorm.replaceAll("\\bmei[ao]\\s+(kg|kilos?|quilos?)\\b", "0.5 $1");

        String[] tokens = resultado.split("\\s+");
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            String substituido = NUMEROS_EXTENSO.get(token);

            if (("um".equals(token) || "uma".equals(token)) && substituido != null) {
                String anterior = i > 0 ? tokens[i - 1] : "";
                boolean contextoPedido = i == 0
                        || Set.of("quero", "queria", "bota", "coloca", "adiciona", "acrescenta", "manda", "pega", "inclui", "comprar", "e", "mais").contains(anterior);
                if (!contextoPedido) {
                    substituido = null;
                }
            }

            if (i > 0) sb.append(' ');
            sb.append(substituido != null ? substituido : token);
        }

        return sb.toString();
    }

    private Optional<BotConversaResponse> tentarProcessarPedidoLista(
            String sessaoId,
            String mensagemOriginal,
            String mensagemNorm,
            List<ProdutoBotDTO> catalogo,
            List<ProdutoBotDTO> emContexto,
            BigDecimal subtotalAnterior
    ) {
        if (mensagemNorm.matches("^(quero |gostaria de |vou )?(fazer|montar|iniciar|comecar) (um |o |meu )?pedido$")) {
            return Optional.of(new BotConversaResponse(
                    "Perfeito! Pode me mandar os itens e as quantidades direto aqui no chat.\n\nEx.: `200g de albumina, 100g de camomila e um whey de morango`.\n\nDepois é só pedir **\"ver meu pedido\"** ou **\"meu subtotal\"** para conferir!",
                    List.of()
            ));
        }

        String normComNumeros = converterNumerosPorExtenso(mensagemNorm);

        if (emContexto.size() == 1 && normComNumeros.matches("^(quero|bota|coloca|adiciona|manda|pega)?\\s*\\d+(?:[.,]\\d+)?\\s*(kg|kilos?|quilos?|g|gr|gramas?|un|unid(?:ade|ades)?|potes?|pacotes?)?$")) {
            ProdutoBotDTO alvo = emContexto.get(0);
            String fraseComNome = normComNumeros + " " + alvo.nome();
            return processarTrechosPedido(sessaoId, List.of(fraseComNome), catalogo, subtotalAnterior);
        }

        String textoPreparado = converterNumerosPorExtenso(normalizar(mensagemOriginal));
        String[] partes = textoPreparado.split("[,;\\n]+|\\s+e\\s+(?=\\d)");
        List<String> trechosComQuantidade = new ArrayList<>();

        for (String parte : partes) {
            String limpa = limparVerbosIniciaisPedido(parte.trim());
            if (PADRAO_ITEM_PEDIDO.matcher(limpa).find()) {
                trechosComQuantidade.add(limpa);
            }
        }

        if (trechosComQuantidade.isEmpty()) {
            return Optional.empty();
        }

        return processarTrechosPedido(sessaoId, trechosComQuantidade, catalogo, subtotalAnterior);
    }

    private Optional<BotConversaResponse> processarTrechosPedido(
            String sessaoId,
            List<String> trechosNorm,
            List<ProdutoBotDTO> catalogo,
            BigDecimal subtotalAnterior
    ) {
        List<ItemCarrinhoBotDTO> adicionados = new ArrayList<>();
        List<String> linhasConfirmacao = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        BigDecimal valorEstimadoAdicionado = BigDecimal.ZERO;

        for (String trecho : trechosNorm) {
            Matcher m = PADRAO_ITEM_PEDIDO.matcher(trecho);
            if (!m.find()) continue;

            double valorQtd;
            try {
                valorQtd = Double.parseDouble(m.group(1).replace(",", "."));
            } catch (NumberFormatException e) {
                continue;
            }
            if (valorQtd <= 0) continue;

            String unidadeInformada = m.group(2) != null ? m.group(2).toLowerCase(Locale.ROOT) : "";
            String nomeBuscado = m.group(3) != null ? m.group(3).trim() : "";

            List<ProdutoBotDTO> encontrados = buscarPorNomeProduto(nomeBuscado, catalogo, 1);
            if (encontrados.isEmpty()) {
                avisos.add("• Não encontrei **" + nomeBuscado + "** no catálogo.");
                continue;
            }

            ProdutoBotDTO produto = encontrados.get(0);
            int estoqueDisponivel = produto.estoque() != null ? produto.estoque() : 0;

            if (estoqueDisponivel <= 0) {
                avisos.add("• **" + produto.nome() + "** está indisponível no momento.");
                continue;
            }

            int quantidadeFinal;
            String textoQtd;

            if (produto.vendaPorPeso()) {
                int gramasPedidas;
                if (unidadeInformada.startsWith("k") || unidadeInformada.startsWith("q")) {
                    gramasPedidas = (int) Math.round(valorQtd * 1000);
                } else if (unidadeInformada.startsWith("g")) {
                    gramasPedidas = (int) Math.round(valorQtd);
                } else {
                    gramasPedidas = valorQtd <= 10 ? (int) Math.round(valorQtd * 1000) : (int) Math.round(valorQtd);
                }

                if (gramasPedidas > estoqueDisponivel) {
                    quantidadeFinal = estoqueDisponivel;
                    textoQtd = quantidadeFinal + "g (máximo disponível em estoque)";
                } else {
                    quantidadeFinal = gramasPedidas;
                    textoQtd = quantidadeFinal + "g";
                }

                if (produto.preco() != null) {
                    BigDecimal estimado = produto.preco()
                            .divide(BigDecimal.valueOf(1000), 4, RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(quantidadeFinal));
                    valorEstimadoAdicionado = valorEstimadoAdicionado.add(estimado);
                }
            } else {
                int unidPedidas = Math.max(1, (int) Math.round(valorQtd));
                if (unidPedidas > estoqueDisponivel) {
                    quantidadeFinal = estoqueDisponivel;
                    textoQtd = quantidadeFinal + " un. (máximo disponível em estoque)";
                } else {
                    quantidadeFinal = unidPedidas;
                    textoQtd = quantidadeFinal + " un.";
                }

                if (produto.preco() != null) {
                    BigDecimal estimado = produto.preco()
                            .multiply(BigDecimal.valueOf(quantidadeFinal));
                    valorEstimadoAdicionado = valorEstimadoAdicionado.add(estimado);
                }
            }

            if (quantidadeFinal <= 0) continue;

            adicionados.add(new ItemCarrinhoBotDTO(produto, quantidadeFinal));
            linhasConfirmacao.add("✅ **" + textoQtd + "** de **" + produto.nome() + "**");
        }

        if (adicionados.isEmpty() && avisos.isEmpty()) {
            return Optional.empty();
        }

        List<ProdutoBotDTO> sugestoesCrossSell = List.of();

        if (!adicionados.isEmpty()) {
            List<ProdutoBotDTO> produtosAdicionados = adicionados.stream()
                    .map(ItemCarrinhoBotDTO::produto)
                    .toList();
            contextoProdutosPorSessao.put(sessaoId, produtosAdicionados);
            registrarMostrados(sessaoId, produtosAdicionados);
            sugestoesCrossSell = buscarSugestoesCrossSell(produtosAdicionados, catalogo, 2);
        }

        StringBuilder sb = new StringBuilder();
        if (!linhasConfirmacao.isEmpty()) {
            sb.append("Adicionei ao seu pedido:\n").append(String.join("\n", linhasConfirmacao));
        }
        if (!avisos.isEmpty()) {
            if (!sb.isEmpty()) sb.append("\n\n");
            sb.append(String.join("\n", avisos));
        }

        if (!adicionados.isEmpty()) {
            BigDecimal totalAcumulado = subtotalAnterior.add(valorEstimadoAdicionado);
            BigDecimal restante = PEDIDO_MINIMO_LOJA.subtract(totalAcumulado);
            if (restante.compareTo(BigDecimal.ZERO) > 0) {
                String faltaStr = String.format(Locale.forLanguageTag("pt-BR"), "R$ %.2f", restante);
                sb.append("\n\n💡 **Pedido mínimo:** ainda faltam **").append(faltaStr)
                        .append("** para atingir o mínimo de **R$ 10,00**.");
            }
        }

        if (!sugestoesCrossSell.isEmpty()) {
            sb.append("\n\n🌿 **Combina bem com o seu pedido:** ")
                    .append(formatarListaNomes(sugestoesCrossSell))
                    .append(". Quer adicionar algum?");
        }

        sb.append("\n\nSe quiser conferir tudo, digite **\"ver meu pedido\"** ou clique abaixo para finalizar.");

        return Optional.of(new BotConversaResponse(sb.toString(), sugestoesCrossSell, adicionados));
    }

    private List<ProdutoBotDTO> buscarSugestoesCrossSell(
            List<ProdutoBotDTO> produtosBase,
            List<ProdutoBotDTO> catalogo,
            int limite
    ) {
        if (produtosBase == null || produtosBase.isEmpty() || catalogo == null || catalogo.isEmpty()) {
            return List.of();
        }

        Set<Long> idsBase = produtosBase.stream()
                .map(ProdutoBotDTO::id)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<String> alvosSugestao = new ArrayList<>();
        for (ProdutoBotDTO base : produtosBase) {
            String combinado = normalizar(Objects.toString(base.nome(), "") + " " + Objects.toString(base.categoriaNome(), ""));
            for (Map.Entry<String, List<String>> entry : DICAS_CROSS_SELL.entrySet()) {
                if (combinado.contains(entry.getKey())) {
                    alvosSugestao.addAll(entry.getValue());
                }
            }
        }

        List<ProdutoBotDTO> disponiveis = catalogo.stream()
                .filter(p -> p.id() != null && !idsBase.contains(p.id()))
                .filter(p -> p.estoque() == null || p.estoque() > 0)
                .toList();

        if (disponiveis.isEmpty()) return List.of();

        if (!alvosSugestao.isEmpty()) {
            List<ProdutoBotDTO> casados = disponiveis.stream()
                    .filter(p -> {
                        String alvoProd = normalizar(Objects.toString(p.nome(), "") + " " + Objects.toString(p.categoriaNome(), ""));
                        return alvosSugestao.stream().anyMatch(alvoProd::contains);
                    })
                    .limit(limite)
                    .toList();
            if (!casados.isEmpty()) {
                return casados;
            }
        }

        return disponiveis.stream().limit(limite).toList();
    }

    private String limparVerbosIniciaisPedido(String norm) {
        return norm.replaceFirst(
                "^(eu\\s+)?(quero|queria|gostaria\\s+de|vou\\s+querer|me\\s+ve|me\\s+da|bota|coloca|adiciona|acrescenta|manda|pega|inclui|comprar)\\s+",
                ""
        ).trim();
    }

    private Optional<BotConversaResponse> tentarResolverContraResposta(
            String sessaoId,
            String mensagemNorm,
            List<ProdutoBotDTO> emContexto,
            Set<Long> jaMostrados,
            boolean pediuOutro,
            List<ProdutoBotDTO> catalogo
    ) {
        if (pediuOutro) {
            List<ProdutoBotDTO> restantes = emContexto.stream()
                    .filter(p -> p.id() == null || !jaMostrados.contains(p.id()))
                    .toList();
            if (!restantes.isEmpty()) {
                registrarMostrados(sessaoId, restantes);
                return Optional.of(montarRespostaDetalheProduto(restantes.get(0), restantes, catalogo));
            }
            return Optional.empty();
        }

        List<ProdutoBotDTO> escolhidosPorNome = buscarPorNomeProduto(mensagemNorm, emContexto, 4);
        if (!escolhidosPorNome.isEmpty()) {
            contextoProdutosPorSessao.put(sessaoId, escolhidosPorNome);
            registrarMostrados(sessaoId, escolhidosPorNome);
            return Optional.of(montarRespostaDetalheProduto(escolhidosPorNome.get(0), escolhidosPorNome, catalogo));
        }

        if (emContexto.size() == 1 && ehPerguntaSobreItemAtual(mensagemNorm)) {
            ProdutoBotDTO atual = emContexto.get(0);
            return Optional.of(montarRespostaDetalheProduto(atual, List.of(atual), catalogo));
        }

        if (mensagemNorm.contains("mais barato") || mensagemNorm.contains("mais em conta") || mensagemNorm.contains("menor preco")) {
            ProdutoBotDTO maisBarato = emContexto.stream()
                    .filter(p -> p.preco() != null)
                    .min(Comparator.comparing(ProdutoBotDTO::preco))
                    .orElse(emContexto.get(0));
            contextoProdutosPorSessao.put(sessaoId, List.of(maisBarato));
            return Optional.of(montarRespostaDetalheProduto(maisBarato, List.of(maisBarato), catalogo));
        }

        if (mensagemNorm.contains("mais caro") || mensagemNorm.contains("maior preco")) {
            ProdutoBotDTO maisCaro = emContexto.stream()
                    .filter(p -> p.preco() != null)
                    .max(Comparator.comparing(ProdutoBotDTO::preco))
                    .orElse(emContexto.get(0));
            contextoProdutosPorSessao.put(sessaoId, List.of(maisCaro));
            return Optional.of(montarRespostaDetalheProduto(maisCaro, List.of(maisCaro), catalogo));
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
                                if (contemPalavraInteira(alvo, termo) || correspondeAproximado(alvo, termo)) {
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
                    return Optional.of(montarRespostaDetalheProduto(filtrados.get(0), filtrados, catalogo));
                }
            }
        }

        return Optional.empty();
    }

    private BotConversaResponse montarRespostaDetalheProduto(
            ProdutoBotDTO principal,
            List<ProdutoBotDTO> cards,
            List<ProdutoBotDTO> catalogo
    ) {
        String desc = catalogoIaService.obterDescricaoProduto(principal.id());
        String precoStr = principal.preco() != null
                ? String.format(Locale.forLanguageTag("pt-BR"), " (R$ %.2f)", principal.preco())
                : "";

        String baseTexto = (desc != null && !desc.isBlank())
                ? "**" + principal.nome() + "**" + precoStr + ": " + desc
                : "Aqui está **" + principal.nome() + "**" + precoStr + ". Toque em \"+ Adicionar\" ou diga a quantidade que deseja:";

        List<ProdutoBotDTO> crossSell = buscarSugestoesCrossSell(List.of(principal), catalogo, 2);
        if (!crossSell.isEmpty()) {
            baseTexto += "\n\n💡 **Costuma combinar com:** " + formatarListaNomes(crossSell) + ".";
        }

        return new BotConversaResponse(baseTexto, cards);
    }

    private void registrarPendenteSeRelevante(String mensagemOriginal, String mensagemNorm) {
        if (mensagemOriginal == null || mensagemOriginal.isBlank() || mensagemNorm.length() < 3) {
            return;
        }
        Set<String> ruidos = Set.of(
                "oi", "ola", "bom dia", "boa tarde", "boa noite",
                "ok", "blz", "beleza", "valeu", "obrigado", "obrigada", "tchau"
        );
        if (ruidos.contains(mensagemNorm)) {
            return;
        }
        String limitada = mensagemOriginal.length() > 255
                ? mensagemOriginal.substring(0, 255).trim()
                : mensagemOriginal.trim();

        try {
            conhecimentoIaService.registrarPerguntaPendente(limitada);
        } catch (Exception ignored) {
        }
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
                        } else if (correspondeAproximado(nomeNorm, termo)) {
                            pontos += 7;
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
                        if (contemPalavraInteira(alvo, termo) || correspondeAproximado(alvo, termo)) {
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

    // =========================================================================
    // TOLERÂNCIA A ERROS LEVES DE DIGITAÇÃO (DISTÂNCIA DE LEVENSHTEIN)
    // =========================================================================
    private boolean correspondeAproximado(String textoAlvo, String termo) {
        if (textoAlvo == null || termo == null || termo.length() < 4 || textoAlvo.isBlank()) {
            return false;
        }
        int maxDist = termo.length() >= 5 ? 2 : 1;

        for (String palavra : textoAlvo.split("\\s+")) {
            if (palavra.length() < 4) continue;

            if (termo.length() >= 5 && palavra.length() >= 5) {
                int prefixoComum = 0;
                int minLen = Math.min(palavra.length(), termo.length());
                while (prefixoComum < minLen && palavra.charAt(prefixoComum) == termo.charAt(prefixoComum)) {
                    prefixoComum++;
                }
                if (prefixoComum >= 4 && Math.abs(palavra.length() - termo.length()) <= 2) {
                    return true;
                }
            }

            if (Math.abs(palavra.length() - termo.length()) > maxDist) continue;
            if (distanciaLevenshtein(palavra, termo) <= maxDist) {
                return true;
            }
        }
        return false;
    }

    private int distanciaLevenshtein(String a, String b) {
        int[] anterior = new int[b.length() + 1];
        int[] atual = new int[b.length() + 1];

        for (int j = 0; j <= b.length(); j++) {
            anterior[j] = j;
        }

        for (int i = 1; i <= a.length(); i++) {
            atual[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int custo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                atual[j] = Math.min(
                        Math.min(atual[j - 1] + 1, anterior[j] + 1),
                        anterior[j - 1] + custo
                );
            }
            int[] temp = anterior;
            anterior = atual;
            atual = temp;
        }

        return anterior[b.length()];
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

        List<String> resultado = new ArrayList<>();
        for (String bruto : norm.split("\\s+")) {
            String t = bruto.trim();
            if (t.length() < 2 || STOPWORDS.contains(t)) continue;
            if (!resultado.contains(t)) resultado.add(t);

            if (t.length() > 3 && t.endsWith("s")) {
                String singular = t.substring(0, t.length() - 1);
                if (!STOPWORDS.contains(singular) && !resultado.contains(singular)) {
                    resultado.add(singular);
                }
            }
        }
        return resultado;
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
                .replaceAll("[^a-z0-9.,\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}