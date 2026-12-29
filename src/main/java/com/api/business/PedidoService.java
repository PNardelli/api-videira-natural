package com.api.business;

import com.api.apiExterno.mercadoPago.MercadoPagoService;
import com.api.dto.FreteResponseDTO;
import com.api.dto.ItemPedidoResponseDTO;
import com.api.dto.PedidoResponseDTO;
import com.api.dto.requests.ItemCarrinhoRequest;
import com.api.dto.requests.PedidoRequest;
import com.api.eNum.*;
import com.api.entity.ItemPedido;
import com.api.entity.Pedido;
import com.api.entity.ProdutoFornecedor;
import com.api.repository.ItemPedidoRepository;
import com.api.repository.PedidoRepository;
import com.api.repository.ProdutoFornecedorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PedidoService {

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ItemPedidoRepository itemPedidoRepository;

    @Autowired
    private VendaService vendaService;

    @Autowired
    private ProdutoFornecedorRepository produtoFornecedorRepository;

    @Autowired
    private EstoqueService estoqueService;

    @Autowired
    private MercadoPagoService mercadoPagoService;

    @Autowired
    private ConfiguracaoFreteService freteService;

    @Autowired
    private PushNotificationService notificationService;

    final static String VITA = "51160-070 / 245";
    final static String LUAR_DO_PARQUE = "51160-070 / 245";
    final static String MIRANTE = "51160-070 / 245";

    @Transactional
    @CacheEvict(value = "vitrineCache", allEntries = true)
    public ResponseEntity<?> criarPedidoPDV(PedidoRequest request) {
        Pedido pedidoSalvo = criarPedidoInterno(request);
        return ResponseEntity.ok(pedidoSalvo);
    }

    @Transactional
    @CacheEvict(value = "vitrineCache", allEntries = true)
    public Pedido criarPedidoInterno(PedidoRequest request) {
        if (request == null || request.getItens() == null || request.getItens().isEmpty()) {
            throw new IllegalArgumentException("O pedido não possui itens.");
        }

        try {
            // 1. Montar os dados do pedido
            Pedido pedido = montarPedidoComFreteClienteEndereco(request);

            // 2. Descrição dos produtos para checklist
            pedido.setProduto(montarDescricaoProdutos(request.getItens()));

            // 3. Salvar pedido
            if (FormaPagamento.PAGAR_NA_LOJA.equals(pedido.getFormaPagamento())) {
                pedido.setEtapa(StatusPedido.EM_PREPARACAO);
                pedido.setPagoLoja(true);
            } else {
                pedido.setEtapa(StatusPedido.CRIADO);
            }

            Pedido pedidoCriado = pedidoRepository.save(pedido);

            processarItensEFracionarLotes(pedidoCriado, request.getItens());

            try {
                String linkReal = mercadoPagoService.criarPreferenciaCheckout(
                        pedidoCriado,
                        request.getItens()
                );

                pedidoCriado.setLinkPagamento(linkReal);

                pedidoRepository.save(pedidoCriado);
                notificationService.notificarEtapaPedido(pedido);

                // 4. Retornar pedido criado
                return pedidoCriado;
            } catch (Exception e) {
                throw new RuntimeException("Erro ao criar Link de pagamento: " + e.getMessage(), e);
            }

        } catch (Exception e) {
            throw new RuntimeException("Erro ao criar pedido: " + e.getMessage(), e);
        }
    }

    @Transactional
    public ResponseEntity<?> efetuarVendaReservado(Pedido pedido) {
        return ResponseEntity.ok(vendaService.finalizarVendaPedido(pedido));
    }

    public ResponseEntity<Void> cancelarPedido(Pedido pedido) {
        estoqueService.cancelarResevaPedido(pedido.getId());
        notificationService.notificarEtapaPedido(pedido);

        return ResponseEntity.ok().build();
    }

    public PedidoResponseDTO toResponseDTO(Pedido p) {
        List<ItemPedidoResponseDTO> itensMapeados = (p.getItens() == null)
                ? List.of()
                : p.getItens().stream().map(this::mapearItemPedidoDTO).collect(Collectors.toList());

        return new PedidoResponseDTO(
                p.getId(),
                p.getClienteId(),
                p.getClienteNome(),
                p.getWhatsapp(),
                p.getProduto(),
                p.getLogradouro(),
                p.getNumero(),
                p.getComplemento(),
                p.getBairro(),
                p.getCep(),
                p.getSubtotal(),
                p.getDesconto(),
                p.getTotalFinal(),
                p.getValorFrete(),
                p.getLinkPagamento(),
                p.getCanalVenda() != null ? p.getCanalVenda().name() : null,
                p.getTipoEntrega() != null ? p.getTipoEntrega().name() : null,
                p.getFormaPagamento() != null ? p.getFormaPagamento().name() : null,
                p.getEtapa() != null ? p.getEtapa().name() : null,
                p.getObservacao(),
                p.getQuoteId(),
                p.getTrackingUrl(),
                p.getDataHora(),
                itensMapeados
        );
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDTO> listarPedidosRecentes(LocalDateTime data) {
        List<Pedido> pedidos = pedidoRepository.findRecentesComItens(data);

        return pedidos.stream()
                .map(this::toResponseDTO)
                .collect(Collectors.toList());
    }

    private ItemPedidoResponseDTO mapearItemPedidoDTO(ItemPedido i) {
        var pf = i.getProdutoFornecedor();
        var prod = pf != null ? pf.getProduto() : null;

        String nomeItem = prod != null ? prod.getNome() : i.getNomeProduto();

        Long produtoFornecedorId = pf != null ? pf.getId() : null;
        Long produtoId = i.getProdutoId() != null
                ? i.getProdutoId()
                : (prod != null ? prod.getId() : null);

        String statusReserva = i.getStatusReserva() != null
                ? i.getStatusReserva().name()
                : null;

        String imagemUrl = primeiroNaoEmBranco(
                i.getImagemUrl(),
                pf != null ? pf.getImagemUrl() : null,
                prod != null ? prod.getImagemUrl() : null
        );

        return new ItemPedidoResponseDTO(
                i.getId(),
                i.getQuantidade(),
                i.getPrecoUnitario(),
                nomeItem,
                produtoFornecedorId,
                produtoId,
                statusReserva,
                i.getSubtotal(),
                imagemUrl
        );
    }

    private String primeiroNaoEmBranco(String... valores) {
        if (valores == null) return null;
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> enviarPushAguardandoPagamento(Long pedidoId) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new IllegalArgumentException("Pedido #" + pedidoId + " não encontrado."));

        if (pedido.getEtapa() != StatusPedido.AGUARDANDO_PAGAMENTO) {
            throw new IllegalArgumentException("O pedido #" + pedidoId + " não está em Aguardando Pagamento.");
        }

        if (pedido.getClienteId() == null) {
            throw new IllegalArgumentException("Pedido #" + pedidoId + " não possui cliente vinculado.");
        }

        int enviados = notificationService.notificarAguardandoPagamento(pedido);
        if (enviados <= 0) {
            throw new IllegalArgumentException("Cliente não possui inscrição de Push ativa no App/PWA.");
        }

        return Map.of(
                "enviado", true,
                "enviados", enviados,
                "pedidoId", pedido.getId(),
                "message", "Push enviado com sucesso para o App do Pedido #" + pedido.getId() + "!"
        );
    }

    @Transactional
    @CacheEvict(value = "vitrineCache", allEntries = true)
    public Pedido criarPedidoInternoIfood(String ifoodOrderId, PedidoRequest request) {
        if (request == null || request.getItens() == null || request.getItens().isEmpty()) {
            throw new IllegalArgumentException("O pedido do iFood não possui itens.");
        }

        if (ifoodOrderId != null) {
            Optional<Pedido> pedidoExistente = pedidoRepository.findByIfoodOrderId(ifoodOrderId);
            if (pedidoExistente.isPresent()) {
                return pedidoExistente.get();
            }
        }

        Pedido pedido = new Pedido();
        pedido.setIfoodOrderId(ifoodOrderId);
        pedido.setCanalVenda(TipoVenda.IFOOD);
        pedido.setTipoEntrega(request.getTipoEntrega() != null ? request.getTipoEntrega() : TipoEntrega.DELIVERY);

        if (request.getCliente() != null) {
            pedido.setClienteId(request.getCliente().id());
            pedido.setClienteNome(request.getCliente().nome());
            pedido.setWhatsapp(request.getCliente().whatsapp());

            if (request.getCliente().cep() != null && !request.getCliente().cep().isBlank()) {
                pedido.setLogradouro(request.getCliente().logradouro());
                pedido.setNumero(request.getCliente().numero());
                pedido.setBairro(request.getCliente().bairro());
                pedido.setCep(request.getCliente().cep());
                pedido.setComplemento(request.getCliente().complemento());
            }
        }

        pedido.setSubtotal(request.getSubtotal());
        pedido.setDesconto(request.getDesconto() != null ? request.getDesconto() : BigDecimal.ZERO);
        pedido.setValorFrete(request.getAcrescimo() != null ? request.getAcrescimo() : BigDecimal.ZERO);
        pedido.setTotalFinal(request.getTotalFinal());
        pedido.setCodigoCupom(request.getCodigoCupom());
        pedido.setDataHora(LocalDateTime.now());
        pedido.setEtapa(StatusPedido.AGUARDANDO_PAGAMENTO);

        if (request.getFormaPagamento() != null && !request.getFormaPagamento().isBlank()) {
            pedido.setFormaPagamento(FormaPagamento.valueOf(request.getFormaPagamento().trim().toUpperCase()));
        }

        pedido.setProduto(montarDescricaoProdutos(request.getItens()));

        Pedido pedidoCriado = pedidoRepository.save(pedido);
        processarItensEFracionarLotes(pedidoCriado, request.getItens());

        return pedidoCriado;
    }

    public void vincularMotoboy(Long pedidoId, Long motoboyId) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido não encontrado"));

        pedido.setMotoboyId(motoboyId);

        pedidoRepository.save(pedido);
    }

    /*
    METODOS PRIVADOS
     */
    private List<ItemPedido> pedidoRequestToPedido(PedidoRequest pedidoRequest) {
        if (pedidoRequest.getItens() == null) {
            return new ArrayList<>();
        }

        return pedidoRequest.getItens().stream()
                .map(dto -> {
                    ItemPedido item = new ItemPedido();
                    item.setPrecoUnitario(dto.getPreco());
                    item.setQuantidade(dto.getQuantidade());
                    item.setSubtotal(dto.getSubTotal());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private Pedido montarPedidoComFreteClienteEndereco(PedidoRequest request) throws UnsupportedEncodingException {
        Pedido pedido = new Pedido();
        TipoVenda tipoVenda = TipoVenda.valueOf(request.getCanalVenda());

        if (request.getTipoEntrega().equals(TipoEntrega.DELIVERY) && !request.isFreteGratis() && !tipoVenda.equals(TipoVenda.APP)) {
            FreteResponseDTO responseDTO = freteService.calcularFreteParaCliente(request.getCliente(), TipoVenda.ONLINE);
            pedido.setValorFrete(responseDTO.valorFrete());
        } else if (tipoVenda.equals(TipoVenda.APP)) {
            pedido.setValorFrete(request.getAcrescimo());
        } else {
            pedido.setValorFrete(BigDecimal.ZERO);
        }

        String cep = (request.getCliente() != null) ? request.getCliente().cep() : null;
        String obs = request.getObservacao();
        String quoteId = request.getQuoteId();

        if (cep != null && !cep.trim().isEmpty()) {
            pedido.setLogradouro(request.getCliente().logradouro());
            pedido.setNumero(request.getCliente().numero());
            pedido.setBairro(request.getCliente().bairro());
            pedido.setCep(request.getCliente().cep());
            pedido.setComplemento(request.getCliente().complemento());
        }

        pedido.setClienteId(request.getCliente().id());
        pedido.setClienteNome(request.getCliente().nome());
        pedido.setWhatsapp(request.getCliente().whatsapp());
        pedido.setSubtotal(request.getSubtotal());
        pedido.setDesconto(request.getDesconto());
        pedido.setTotalFinal(request.getTotalFinal());
        pedido.setCanalVenda(TipoVenda.valueOf(request.getCanalVenda()));
        pedido.setTipoEntrega(request.getTipoEntrega());
        pedido.setCodigoCupom(request.getCodigoCupom());
        pedido.setObservacao((obs != null && !obs.isBlank()) ? obs.trim() : "S/ Observação");
        pedido.setQuoteId((quoteId != null && !quoteId.isBlank()) ? quoteId.trim() : "S/ Ifood Parceiro");
        pedido.setDistanciaKm(request.getDistanciaKm() != null ? request.getDistanciaKm() : 0);

        if (request.getFormaPagamento() != null && !request.getFormaPagamento().isBlank()) {
            pedido.setFormaPagamento(FormaPagamento.valueOf(request.getFormaPagamento().trim().toUpperCase()));
        }

        return pedido;
    }

    private void processarItensEFracionarLotes(Pedido pedidoCriado, List<ItemCarrinhoRequest> itensRequest) {
        List<ItemPedido> itensParaSalvar = new ArrayList<>();

        for (var itemRequest : itensRequest) {
            TipoVenda canalVenda = pedidoCriado.getCanalVenda();
            BigDecimal quantidadeParaReserva = itemRequest.getQuantidade();
            boolean ehPesoEmGramas = Boolean.FALSE.equals(itemRequest.getIsUnidade());

            if ((canalVenda.equals(TipoVenda.APP) || canalVenda.equals(TipoVenda.IFOOD)) && ehPesoEmGramas) {
                quantidadeParaReserva = quantidadeParaReserva
                        .divide(BigDecimal.valueOf(1000), 4, RoundingMode.HALF_UP);
            }

            List<ProdutoFornecedor> lotes = produtoFornecedorRepository.findAtivosPorProduto(itemRequest.getProdutoId());

            BigDecimal estoqueTotalDisponivel = lotes.stream()
                    .map(ProdutoFornecedor::getQuantidade)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (estoqueTotalDisponivel.compareTo(quantidadeParaReserva) < 0) {
                throw new RuntimeException("Estoque insuficiente para o produto: " + itemRequest.getNome());
            }

            BigDecimal quantidadeRestanteDoPedido = quantidadeParaReserva;

            for (ProdutoFornecedor lote : lotes) {
                if (quantidadeRestanteDoPedido.compareTo(BigDecimal.ZERO) <= 0) {
                    break;
                }

                BigDecimal estoqueAtualNoLote = lote.getQuantidade();
                BigDecimal quantidadeRetiradaDesteLote;

                if (estoqueAtualNoLote.compareTo(quantidadeRestanteDoPedido) >= 0) {
                    quantidadeRetiradaDesteLote = quantidadeRestanteDoPedido;
                    quantidadeRestanteDoPedido = BigDecimal.ZERO;
                } else {
                    quantidadeRetiradaDesteLote = estoqueAtualNoLote;
                    quantidadeRestanteDoPedido = quantidadeRestanteDoPedido.subtract(estoqueAtualNoLote);
                }

                estoqueService.reservarEstoquePedido(lote, quantidadeRetiradaDesteLote);

                ItemPedido itemPedido = new ItemPedido();
                itemPedido.setPedido(pedidoCriado);
                itemPedido.setProdutoId(itemRequest.getProdutoId());
                itemPedido.setNomeProduto(itemRequest.getNome());
                itemPedido.setQuantidade(quantidadeRetiradaDesteLote);
                itemPedido.setPrecoUnitario(lote.getPrecoVenda());
                itemPedido.setSubtotal(lote.getPrecoVenda().multiply(quantidadeRetiradaDesteLote));
                itemPedido.setProdutoFornecedor(lote);
                itemPedido.setStatusReserva(StatusItemPedido.RESERVADO);
                itemPedido.setImagemUrl(primeiroNaoEmBranco(
                        lote.getImagemUrl(),
                        lote.getProduto() != null ? lote.getProduto().getImagemUrl() : null
                ));

                itensParaSalvar.add(itemPedido);
            }
        }

        itemPedidoRepository.saveAll(itensParaSalvar);
    }

    private String montarDescricaoProdutos(List<ItemCarrinhoRequest> itens) {
        if (itens == null || itens.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (ItemCarrinhoRequest item : itens) {
            if (item == null || item.getQuantidade() == null) {
                continue;
            }

            BigDecimal qtd = new BigDecimal(item.getQuantidade().toString());
            boolean ehUnidade = "UN".equalsIgnoreCase(item.getUnidade())
                    || "UNIDADE".equalsIgnoreCase(item.getUnidade())
                    || Boolean.TRUE.equals(item.getIsUnidade());

            if (ehUnidade) {
                String qtdUn = qtd.stripTrailingZeros().toPlainString();
                sb.append(qtdUn)
                        .append("x ")
                        .append(item.getNome())
                        .append("; ");
            } else {
                BigDecimal gramas = qtd.stripTrailingZeros();
                String qtdPesoFormatada;

                if (gramas.compareTo(BigDecimal.valueOf(1000)) >= 0) {
                    BigDecimal kg = gramas.divide(BigDecimal.valueOf(1000)).stripTrailingZeros();
                    qtdPesoFormatada = kg.toPlainString() + "kg";
                } else {
                    qtdPesoFormatada = gramas.toPlainString() + "g";
                }

                sb.append(qtdPesoFormatada)
                        .append(" - ")
                        .append(item.getNome())
                        .append("; ");
            }
        }

        return sb.toString();
    }
}