package com.api.apiExterno.ifood.business;

import com.api.apiExterno.ifood.IfoodAuthService;
import com.api.apiExterno.ifood.dto.RetornoEntregaIfood;
import com.api.business.ConfiguracaoFreteService;
import com.api.business.PedidoService;
import com.api.dto.ClientePdvDTO;
import com.api.dto.CoordenadaDTO;
import com.api.dto.CotacaoIfoodDTO;
import com.api.entity.Pedido;
import com.api.repository.PedidoRepository;
import com.api.uteis.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class IfoodEntregaParceiraService {

    private static final Logger log = LoggerFactory.getLogger(IfoodEntregaParceiraService.class);
    private static final String SHIPPING_BASE_URL = "https://merchant-api.ifood.com.br/shipping/v1.0";

    @Autowired
    private ConfiguracaoFreteService configuracaoFreteService;

    @Autowired
    private IfoodAuthService ifoodAuthService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private Util util;

    @Value("${ifood.api.merchant-id}")
    private String merchantId;

    private HttpHeaders buildHeaders(String bearerToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearerToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return headers;
    }

    public CotacaoIfoodDTO cotarFretePorEndereco(ClientePdvDTO cliente) throws UnsupportedEncodingException {
        String clienteMontado = cliente.logradouro() + ", "
                + cliente.numero() + ", "
                + cliente.bairro() + ", "
                + cliente.localidade();

        CoordenadaDTO destino = configuracaoFreteService.buscarCoordenadas(clienteMontado + "&format=json");

        if (destino == null) {
            destino = configuracaoFreteService.buscarCoordenadaViaAwesomeApi(cliente.cep());
        }

        if (destino == null) {
            throw new IllegalStateException("Não foi possível obter coordenadas do endereço: " + clienteMontado);
        }

        return cotarFretePorCoordenadas(destino.latitude(), destino.longitude());
    }

    @SuppressWarnings("unchecked")
    public CotacaoIfoodDTO cotarFretePorCoordenadas(double latitude, double longitude) {
        try {
            String bearerToken = ifoodAuthService.obterAccessToken();

            String url = UriComponentsBuilder
                    .fromUriString(SHIPPING_BASE_URL + "/merchants/" + merchantId + "/deliveryAvailabilities")
                    .queryParam("latitude", latitude)
                    .queryParam("longitude", longitude)
                    .toUriString();

            ResponseEntity<Map> response = util.restTemplate().exchange(
                    url,
                    HttpMethod.GET,
                    new HttpEntity<>(buildHeaders(bearerToken)),
                    Map.class
            );

            Map<String, Object> body = response.getBody();
            if (body == null) {
                throw new IllegalStateException("Resposta vazia ao cotar frete no iFood.");
            }

            String quoteId = body.get("id") != null ? String.valueOf(body.get("id")) : null;

            Object quoteObj = body.get("quote");
            BigDecimal valorFrete = BigDecimal.ZERO;
            if (quoteObj instanceof Map<?, ?> quoteMap && quoteMap.get("netValue") != null) {
                valorFrete = new BigDecimal(String.valueOf(quoteMap.get("netValue")));
            }

            if (quoteId == null || quoteId.isBlank()) {
                throw new IllegalStateException("Cotação do iFood não retornou quoteId.");
            }

            return new CotacaoIfoodDTO(valorFrete, quoteId);

        } catch (HttpStatusCodeException ex) {
            log.error("Erro HTTP iFood ao cotar frete [{}]: {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RuntimeException("Falha na cotação iFood: " + ex.getResponseBodyAsString(), ex);
        } catch (Exception e) {
            log.error("Erro inesperado ao cotar frete no iFood: {}", e.getMessage(), e);
            throw new RuntimeException("Erro ao cotar frete no iFood: " + e.getMessage(), e);
        }
    }

    @Transactional
    public Map<String, Object> acionarEntregaParceiraPorPedidoId(Long pedidoId) throws UnsupportedEncodingException {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new IllegalArgumentException("Pedido #" + pedidoId + " não encontrado."));

        if (pedido.getTipoEntrega() == null || !"DELIVERY".equalsIgnoreCase(pedido.getTipoEntrega().name())) {
            throw new IllegalStateException("Apenas pedidos do tipo DELIVERY podem acionar Entrega Parceira.");
        }

        // Evita duplicar chamado se já houver um ID de entrega do iFood salvo (descomente se tiver o campo na entidade)
        if (pedido.getIfoodOrderId() != null && !pedido.getIfoodOrderId().isBlank()) {
            throw new IllegalStateException("A entrega parceira já foi acionada para este pedido.");
        }

        RetornoEntregaIfood retorno = solicitarEntregador(pedido);

        pedido.setIfoodOrderId(retorno.id());
        if (retorno.trackingUrl() != null && !retorno.trackingUrl().isBlank()) {
            pedido.setTrackingUrl(retorno.trackingUrl());
        }

        pedidoRepository.save(pedido);

        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("pedidoId", pedido.getId());
        resposta.put("ifoodOrderId", retorno.id());
        resposta.put("trackingUrl", retorno.trackingUrl() != null ? retorno.trackingUrl() : "");
        resposta.put("message", "Entrega parceira acionada com sucesso! Aguardando motoboy do iFood.");

        return resposta;
    }

    @SuppressWarnings("unchecked")
    public RetornoEntregaIfood solicitarEntregador(Pedido pedido) throws UnsupportedEncodingException {
        try {
            String bearerToken = ifoodAuthService.obterAccessToken();

            String clienteMontado = pedido.getLogradouro() + ", "
                    + pedido.getNumero() + ", "
                    + pedido.getBairro() + ", "
                    + "Bujari"; // TROCAR PELA CIDADE

            CoordenadaDTO destino = configuracaoFreteService.buscarCoordenadas(clienteMontado);
            if (destino == null) {
                destino = configuracaoFreteService.buscarCoordenadaViaAwesomeApi(pedido.getCep());
            }

            BigDecimal valorFrete = pedido.getValorFrete() != null
                    ? pedido.getValorFrete().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            Map<String, Object> deliveryAddress = new LinkedHashMap<>();
            deliveryAddress.put("postalCode", limparDigitos(pedido.getCep()));
            deliveryAddress.put("streetNumber", pedido.getNumero());
            deliveryAddress.put("streetName", pedido.getLogradouro());
            deliveryAddress.put("complement", pedido.getComplemento() != null ? pedido.getComplemento() : "");
            deliveryAddress.put("neighborhood", pedido.getBairro());
            deliveryAddress.put("city", "Bujari");
            deliveryAddress.put("state", "AC");
            deliveryAddress.put("country", "BR");
            deliveryAddress.put("reference", "Pedido #" + pedido.getId());
            deliveryAddress.put("coordinates", Map.of(
                    "latitude", destino.latitude(),
                    "longitude", destino.longitude()
            ));

            Map<String, Object> delivery = new LinkedHashMap<>();
            delivery.put("merchantFee", valorFrete.doubleValue());
            delivery.put("quoteId", pedido.getQuoteId());
            delivery.put("deliveryAddress", deliveryAddress);

            Map<String, Object> customer = Map.of(
                    "name", pedido.getClienteNome(),
                    "phone", Map.of(
                            "countryCode", "55",
                            "areaCode", "81",
                            "number", extrairTelefone9Digitos(pedido.getWhatsapp())
                    )
            );

            List<Map> itensPayload = new ArrayList<>();
            BigDecimal somaItens = BigDecimal.ZERO;

            if (pedido.getItens() != null) {
                for (var itemPedido : pedido.getItens()) {
                    BigDecimal qtdOriginal = itemPedido.getQuantidade();
                    BigDecimal totalItem = itemPedido.getSubtotal().setScale(2, RoundingMode.HALF_UP);

                    int qtdInteira;
                    BigDecimal precoUnitarioIfood;
                    String nomeItem = itemPedido.getNomeProduto();

                    if (qtdOriginal.stripTrailingZeros().scale() > 0 || qtdOriginal.compareTo(BigDecimal.ONE) < 0) {
                        qtdInteira = 1;
                        precoUnitarioIfood = totalItem;
                        int gramas = qtdOriginal.multiply(BigDecimal.valueOf(1000)).intValue();
                        nomeItem = nomeItem + " (" + gramas + "g)";
                    } else {
                        qtdInteira = qtdOriginal.intValue();
                        precoUnitarioIfood = itemPedido.getPrecoUnitario().setScale(2, RoundingMode.HALF_UP);
                    }

                    somaItens = somaItens.add(totalItem);

                    Map<String, Object> itemMap = new LinkedHashMap<>();
                    itemMap.put("id", UUID.randomUUID().toString());
                    itemMap.put("name", nomeItem);
                    itemMap.put("externalCode", String.valueOf(itemPedido.getProdutoId()));
                    itemMap.put("quantity", qtdInteira);
                    itemMap.put("unitPrice", precoUnitarioIfood.doubleValue());
                    itemMap.put("price", precoUnitarioIfood.doubleValue());
                    itemMap.put("optionsPrice", 0);
                    itemMap.put("totalPrice", totalItem.doubleValue());
                    itemMap.put("options", List.of());
                    itensPayload.add(itemMap);
                }
            }

            BigDecimal valorPagamento = somaItens.add(valorFrete).setScale(2, RoundingMode.HALF_UP);

            Map<String, Object> paymentMethod = new LinkedHashMap<>();
            paymentMethod.put("method", "DEBIT");
            paymentMethod.put("type", "OFFLINE");
            paymentMethod.put("value", valorPagamento.doubleValue());
            paymentMethod.put("card", Map.of(
                    "brand", "VISA"
            ));

            Map<String, Object> payments = Map.of(
                    "methods", List.of(paymentMethod)
            );

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("customer", customer);
            payload.put("delivery", delivery);
            payload.put("items", itensPayload);
            payload.put("payments", payments);
            payload.put("displayId", String.valueOf(pedido.getId()));
            payload.put("metadata", Map.of("origem", "Videira Natural"));

            String jsonEnviado = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(payload);
            log.info("PAYLOAD IFOOD JSON: {}", jsonEnviado);

            String url = SHIPPING_BASE_URL + "/merchants/" + merchantId + "/orders";

            ResponseEntity<Map> response = util.restTemplate().exchange(
                    url,
                    HttpMethod.POST,
                    new HttpEntity<>(payload, buildHeaders(bearerToken)),
                    Map.class
            );

            Map<String, Object> body = response.getBody();
            if (body != null && body.get("id") != null) {
                String id = String.valueOf(body.get("id"));
                String trackingUrl = body.get("trackingUrl") != null ? String.valueOf(body.get("trackingUrl")) : null;
                return new RetornoEntregaIfood(id, trackingUrl);
            }

            throw new IllegalStateException("iFood não retornou o ID da entrega solicitada.");

        } catch (HttpStatusCodeException ex) {
            log.error("Erro HTTP iFood ao solicitar entregador [{}]: {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new RuntimeException("Falha ao solicitar entregador iFood: " + ex.getResponseBodyAsString(), ex);
        } catch (Exception e) {
            log.error("Erro ao solicitar entregador iFood: {}", e.getMessage(), e);
            throw new RuntimeException("Erro ao solicitar entregador iFood: " + e.getMessage(), e);
        }
    }

    private String limparDigitos(String valor) {
        return valor.replaceAll("\\D", "");
    }

    private String extrairTelefone9Digitos(String whatsapp) {
        String digitos = limparDigitos(whatsapp);
        return digitos.length() >= 9 ? digitos.substring(digitos.length() - 9) : digitos;
    }
}