package com.api.apiExterno.ifood;

import com.api.entity.Produto;
import com.api.entity.ProdutoFornecedor;
import com.api.repository.ProdutoFornecedorRepository;
import com.api.repository.ProdutoRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/mock-ifood")
@Profile("dev")
public class IfoodMockController {

    private final ProdutoRepository produtoRepository;
    private final ProdutoFornecedorRepository produtoFornecedorRepository;

    private final List<Map<String, String>> filaEventos = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, Map<String, Object>> pedidosMock = new ConcurrentHashMap<>();

    public IfoodMockController(
            ProdutoRepository produtoRepository,
            ProdutoFornecedorRepository produtoFornecedorRepository
    ) {
        this.produtoRepository = produtoRepository;
        this.produtoFornecedorRepository = produtoFornecedorRepository;
    }

    // 1. OAuth2 Token (chamado pelo IfoodAuthService)
    @PostMapping("/authentication/v1.0/oauth/token")
    public Map<String, Object> token() {
        return Map.of(
                "accessToken", "token-dev-" + UUID.randomUUID(),
                "type", "Bearer",
                "expiresIn", 3600
        );
    }

    // 2. Polling de eventos (chamado pelo IfoodPollingService)
    @GetMapping("/order/v1.0/events:polling")
    public List<?> polling() {
        synchronized (filaEventos) {
            return new ArrayList<>(filaEventos);
        }
    }

    // 3. Detalhe do pedido (chamado pelo IfoodPollingService)
    @GetMapping("/order/v1.0/orders/{orderId}")
    public ResponseEntity<?> getOrder(@PathVariable String orderId) {
        Map<String, Object> pedido = pedidosMock.get(orderId);
        return pedido != null ? ResponseEntity.ok(pedido) : ResponseEntity.notFound().build();
    }

    // 4. Acknowledgment (chamado pelo IfoodPollingService)
    @PostMapping("/order/v1.0/events/acknowledgment")
    public ResponseEntity<Void> ack(@RequestBody List<Map<String, Object>> acks) {
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> a : acks) {
            if (a.get("id") != null) {
                ids.add(a.get("id").toString());
            }
        }
        filaEventos.removeIf(ev -> ids.contains(Objects.toString(ev.get("id"), "")));
        return ResponseEntity.accepted().build();
    }

    // 5. Gatilho no Postman para simular chegada de pedido iFood com estoque real de DEV
//    @PostMapping("/simular-evento-pedido")
//    public ResponseEntity<?> simularEventoPedido(
//            @RequestParam(required = false) String externalCode,
//            @RequestParam(defaultValue = "1") BigDecimal quantidade
//    ) {
//        Produto produto = resolverProdutoAtivoPorCodigoExterno(externalCode);
//        if (produto == null) {
//            throw new IllegalArgumentException(
//                    "Produto não encontrado para externalCode: " + externalCode
//            );
//        }
//        String codigoUsado = externalCode;
//
//            for (Produto p : produtoRepository.findAll()) {
//                BigDecimal saldo = produtoFornecedorRepository.findAtivosPorProduto(p.getId())
//                        .stream()
//                        .map(ProdutoFornecedor::getQuantidade)
//                        .filter(Objects::nonNull)
//                        .reduce(BigDecimal.ZERO, BigDecimal::add);
//
//                if (saldo.compareTo(BigDecimal.ZERO) > 0) {
//                    produto = p;
//                    codigoUsado = (p.getCodigoProduto() != null && !p.getCodigoProduto().isBlank())
//                            ? p.getCodigoProduto()
//                            : p.getCodigoBarras();
//                    break;
//                }
//            }
//
//        String orderId = "IFOOD-POLL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
//        String eventId = UUID.randomUUID().toString();
//        BigDecimal preco = produto.getPrecoVenda() != null ? produto.getPrecoVenda() : BigDecimal.TEN;
//        BigDecimal subTotal = preco.multiply(quantidade);
//
//        Map<String, Object> payloadIfood = Map.of(
//                "id", orderId,
//                "orderType", "DELIVERY",
//                "customer", Map.of(
//                        "name", "Cliente Polling DEV",
//                        "phone", Map.of("number", "81991782568")
//                ),
//                "items", List.of(Map.of(
//                        "externalCode", codigoUsado,
//                        "name", produto.getNome(),
//                        "quantity", quantidade,
//                        "unitPrice", preco,
//                        "totalPrice", subTotal
//                )),
//                "total", Map.of(
//                        "subTotal", subTotal,
//                        "deliveryFee", BigDecimal.valueOf(7.00),
//                        "benefits", BigDecimal.ZERO,
//                        "orderAmount", subTotal.add(BigDecimal.valueOf(7.00))
//                ),
//                "delivery", Map.of(
//                        "deliveryAddress", Map.of(
//                                "streetName", "Rua Exemplo",
//                                "streetNumber", "100",
//                                "complement", "Apto 101",
//                                "neighborhood", "Imbiribeira",
//                                "postalCode", "51160070"
//                        )
//                ),
//                "payments", Map.of(
//                        "methods", List.of(Map.of("method", "PIX"))
//                )
//        );
//
//        pedidosMock.put(orderId, payloadIfood);
//        filaEventos.add(Map.of(
//                "id", eventId,
//                "code", "PLC",
//                "orderId", orderId
//        ));
//
//        return ResponseEntity.ok(Map.of(
//                "mensagem", "Evento enfileirado. Aguarde o IfoodPollingService capturar.",
//                "orderId", orderId,
//                "eventId", eventId,
//                "externalCode", codigoUsado,
//                "produto", produto.getNome()
//        ));
//    }
}
