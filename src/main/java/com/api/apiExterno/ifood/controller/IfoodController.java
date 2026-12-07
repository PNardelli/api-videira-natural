//package com.api.apiExterno.ifood.controller;
//
//import com.api.apiExterno.ifood.business.IfoodPedidoService;
//import com.api.dto.ClientePdvDTO;
//import com.api.dto.requests.ItemCarrinhoRequest;
//import com.api.dto.requests.PedidoRequest;
//import com.api.eNum.TipoEntrega;
//import com.api.entity.Pedido;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.http.ResponseEntity;
//import org.springframework.web.bind.annotation.*;
//
//import java.math.BigDecimal;
//import java.util.List;
//import java.util.Map;
//
//@RestController
//@RequestMapping("/api/integracao/ifood")
//@CrossOrigin(origins = "*")
//public class IfoodController {
//
//    @Autowired
//    private IfoodPedidoService ifoodPedidoService;
//
//    public record SimularPedidoIfoodRequest(
//            String ifoodOrderId,
//            TipoEntrega tipoEntrega,
//            ClientePdvDTO cliente,
//            BigDecimal subtotal,
//            BigDecimal desconto,
//            BigDecimal taxaEntrega,
//            BigDecimal totalFinal,
//            String formaPagamento,
//            String codigoCupom,
//            List<ItemCarrinhoRequest> itens
//    ) {}
//
//    @PostMapping("/pedidos/simular")
//    public ResponseEntity<?> simularPedido(@RequestBody PedidoRequest body) {
//        try {
//            Pedido salvo = ifoodPedidoService.importarPedidoIfood(
//                    body.getIfoodOrderId(),
//                    body.getTipoEntrega(),
//                    body.getCliente(),
//                    body.getSubtotal(),
//                    body.getDesconto(),
//                    body.getTaxaEntrega(),
//                    body.getTotalFinal(),
//                    body.getFormaPagamento(),
//                    body.getCodigoCupom(),
//                    body.getItens()
//            );
//            return ResponseEntity.ok(salvo);
//        } catch (Exception e) {
//            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
//        }
//    }
//}