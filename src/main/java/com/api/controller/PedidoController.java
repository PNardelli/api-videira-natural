package com.api.controller; // Ajuste para o seu pacote correto

import com.api.apiExterno.mercadoPago.MercadoPagoService;
import com.api.business.PedidoService;
import com.api.business.PushNotificationService;
import com.api.dto.PedidoResponseDTO;
import com.api.dto.requests.PedidoRequest;
import com.api.eNum.FormaPagamento;
import com.api.eNum.StatusPedido;
import com.api.entity.Pedido;
import com.api.repository.PedidoRepository;
import jakarta.persistence.Table;
import org.apache.commons.lang.enums.Enum;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pedidos")
@CrossOrigin(origins = "*")
public class PedidoController {

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @Autowired
    private PushNotificationService notificationService;

    @GetMapping("/listar")
    @Transactional(readOnly = true)
    public List<PedidoResponseDTO> listarPedidosRecentes() {
        LocalDateTime quatroDiasAtras = LocalDateTime.now().minusDays(4);
        return pedidoService.listarPedidosRecentes(quatroDiasAtras);
    }

    @PostMapping("/criar")
    public ResponseEntity<?> criarPedido(@RequestBody PedidoRequest request) {
        return pedidoService.criarPedidoPDV(request);
    }

    @GetMapping("/cliente/{clienteId}")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PedidoResponseDTO>> listarPedidosPorCliente(@PathVariable Long clienteId) {
        LocalDateTime trintaDiasAtras = LocalDateTime.now().minusDays(30);
        List<PedidoResponseDTO> pedidosFiltrados = pedidoService.listarPedidosRecentes(trintaDiasAtras)
                .stream()
                .filter(p -> p.clienteId() != null && p.clienteId().equals(clienteId))
                .sorted((a, b) -> {
                    if (a.dataHora() == null && b.dataHora() == null) return 0;
                    if (a.dataHora() == null) return 1;
                    if (b.dataHora() == null) return -1;
                    return b.dataHora().compareTo(a.dataHora());
                })
                .toList();
        return ResponseEntity.ok(pedidosFiltrados);
    }

    @PutMapping("/{id}/etapa")
    @Transactional
    public ResponseEntity<PedidoResponseDTO> atualizarEtapa(
            @PathVariable Long id,
            @RequestParam StatusPedido etapa,
            @RequestParam(required = false) FormaPagamento formaPagamento) {

        return pedidoRepository.findById(id).map(pedido -> {
            var etapaAnterior = pedido.getEtapa();

            if (etapaAnterior.equals(StatusPedido.FINALIZADO)) {
                return ResponseEntity.ok(pedidoService.toResponseDTO(pedido));
            }

            pedido.setEtapa(etapa);
            if (etapa.equals(StatusPedido.PAGO) && formaPagamento != null && etapaAnterior.equals(StatusPedido.AGUARDANDO_PAGAMENTO)) {
                pedido.setFormaPagamento(formaPagamento);
                pedidoService.efetuarVendaReservado(pedido);
            }

            if (pedido.getEtapa().equals(StatusPedido.CANCELADO) && !etapaAnterior.equals(StatusPedido.FINALIZADO)) {
                pedidoService.cancelarPedido(pedido);

            }

            if (etapa.equals(StatusPedido.FINALIZADO) && pedido.getPagoLoja()){
                pedido.setEtapa(StatusPedido.AGUARDANDO_PAGAMENTO);
            }

            if (etapa.equals(StatusPedido.PAGO) && pedido.getPagoLoja()){
                pedido.setEtapa(StatusPedido.FINALIZADO);
                pedido.setPagoLoja(true);
            }

            if (etapa.equals(StatusPedido.CANCELADO) && (etapaAnterior.equals(StatusPedido.PAGO) || etapaAnterior.equals(StatusPedido.EM_PREPARACAO) || etapaAnterior.equals(StatusPedido.PRONTO_PARA_RETIRADA))){
                pedido.setEtapa(StatusPedido.CANCELADO);
            }

            Pedido salvo = pedidoRepository.save(pedido);
            notificationService.notificarEtapaPedido(salvo);
            return ResponseEntity.ok(pedidoService.toResponseDTO(salvo));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/notificar-pagamento")
    public ResponseEntity<?> notificarAguardandoPagamento(@PathVariable Long id) {
        try {
            Map<String, Object> resultado = pedidoService.enviarPushAguardandoPagamento(id);
            return ResponseEntity.ok(resultado);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of(
                    "message", "Erro ao enviar notificação push para o pedido #" + id
            ));
        }
    }

    @PutMapping("/{id}/motoboy")
    public ResponseEntity<?> vincularMotoboy(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body
    ) {
        if (body == null || body.get("motoboyId") == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Informe o motoboyId."));
        }

        Long motoboyId = Long.valueOf(body.get("motoboyId").toString());
        pedidoService.vincularMotoboy(id, motoboyId);

        return ResponseEntity.ok(Map.of(
                "message", "Motoboy vinculado com sucesso!",
                "pedidoId", id,
                "motoboyId", motoboyId
        ));
    }
}