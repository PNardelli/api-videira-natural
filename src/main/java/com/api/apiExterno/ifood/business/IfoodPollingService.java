//
//package com.api.apiExterno.ifood.business;
//
//import com.api.apiExterno.ifood.IfoodAuthService;
//import com.api.apiExterno.ifood.dto.IfoodPedidoDetalheDTO;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.core.ParameterizedTypeReference;
//import org.springframework.http.*;
//import org.springframework.scheduling.annotation.Scheduled;
//import org.springframework.stereotype.Service;
//import org.springframework.web.client.RestTemplate;
//
//import java.util.*;
//
//@Service
//public class IfoodPollingService {
//
//    private static final Logger log =
//            LoggerFactory.getLogger(IfoodPollingService.class);
//
//    private final IfoodAuthService authService;
//    private final IfoodPedidoService pedidoService;
//    private final RestTemplate restTemplate;
//
//    @Value("${ifood.api.base-url:https://merchant-api.ifood.com.br}")
//    private String baseUrl;
//
//    @Value("${ifood.integracao.ativa:false}")
//    private boolean integracaoAtiva;
//
//    public IfoodPollingService(
//            IfoodAuthService authService,
//            IfoodPedidoService pedidoService
//    ) {
//        this.authService = authService;
//        this.pedidoService = pedidoService;
//        this.restTemplate = new RestTemplate();
//    }
//
//    @Scheduled(fixedDelayString = "${ifood.polling.delay-ms:30000}")
//    public void executarPolling() {
//        log.info(">>> Ciclo polling iFood | integracaoAtiva={} | baseUrl={}", integracaoAtiva, baseUrl);
//
//        if (!integracaoAtiva) {
//            return;
//        }
//
//        try {
//            String token = authService.obterAccessToken();
//
//            List<Map<String, Object>> eventos =
//                    buscarEventos(token);
//
//            if (eventos == null || eventos.isEmpty()) {
//                return;
//            }
//
//            List<Map<String, Object>> acks = new ArrayList<>();
//
//            for (Map<String, Object> evento : eventos) {
//
//                String eventId =
//                        Objects.toString(evento.get("id"), null);
//
//                String code =
//                        Objects.toString(evento.get("code"), "");
//
//                String orderId =
//                        Objects.toString(evento.get("orderId"), null);
//
//                try {
//
//                    if ("PLC".equalsIgnoreCase(code)
//                            && orderId != null
//                            && !orderId.isBlank()) {
//
//                        IfoodPedidoDetalheDTO detalhe =
//                                buscarDetalhePedido(token, orderId);
//
//                        if (detalhe == null) {
//                            throw new IllegalStateException(
//                                    "Detalhe do pedido iFood não retornado."
//                            );
//                        }
//
//                        pedidoService.importarPedidoDetalheIfood(detalhe);
//
//                        log.info(
//                                "Pedido iFood {} importado com sucesso (evento {}).",
//                                orderId,
//                                eventId
//                        );
//                    }
//
//                    // Confirma somente eventos processados com sucesso.
//                    if (eventId != null && !eventId.isBlank()) {
//                        acks.add(Map.of("id", eventId));
//                    }
//
//                } catch (Exception ex) {
//
//                    log.error(
//                            "Erro ao processar evento iFood {} (pedido {}): {}",
//                            eventId,
//                            orderId,
//                            ex.getMessage(),
//                            ex
//                    );
//                }
//            }
//
//            if (!acks.isEmpty()) {
//                enviarAcknowledgment(token, acks);
//            }
//
//        } catch (Exception ex) {
//
//            log.error(
//                    "Falha no ciclo de polling do iFood: {}",
//                    ex.getMessage(),
//                    ex
//            );
//        }
//    }
//
//    private List<Map<String, Object>> buscarEventos(String token) {
//
//        String url = baseUrl + "/order/v1.0/events:polling";
//
//        HttpEntity<Void> entity =
//                new HttpEntity<>(bearerHeaders(token));
//
//        ResponseEntity<List<Map<String, Object>>> response =
//                restTemplate.exchange(
//                        url,
//                        HttpMethod.GET,
//                        entity,
//                        new ParameterizedTypeReference<List<Map<String, Object>>>() {}
//                );
//
//        if (response.getBody() == null) {
//            return Collections.emptyList();
//        }
//
//        return response.getBody();
//    }
//
//    private IfoodPedidoDetalheDTO buscarDetalhePedido(
//            String token,
//            String orderId
//    ) {
//
//        String url = baseUrl + "/order/v1.0/orders/" + orderId;
//
//        HttpEntity<Void> entity =
//                new HttpEntity<>(bearerHeaders(token));
//
//        ResponseEntity<IfoodPedidoDetalheDTO> response =
//                restTemplate.exchange(
//                        url,
//                        HttpMethod.GET,
//                        entity,
//                        IfoodPedidoDetalheDTO.class
//                );
//
//        return response.getBody();
//    }
//
//    private void enviarAcknowledgment(
//            String token,
//            List<Map<String, Object>> acks
//    ) {
//
//        String url = baseUrl + "/order/v1.0/events/acknowledgment";
//
//        HttpEntity<List<Map<String, Object>>> entity =
//                new HttpEntity<>(acks, bearerHeaders(token));
//
//        restTemplate.exchange(
//                url,
//                HttpMethod.POST,
//                entity,
//                Void.class
//        );
//
//        log.info(
//                "Acknowledgment enviado ao iFood. Total de eventos: {}",
//                acks.size()
//        );
//    }
//
//    private HttpHeaders bearerHeaders(String token) {
//
//        HttpHeaders headers = new HttpHeaders();
//
//        headers.setBearerAuth(token);
//        headers.setContentType(MediaType.APPLICATION_JSON);
//        headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
//
//        return headers;
//    }
//}
