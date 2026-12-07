//package com.api.apiExterno.ifood.business;
//
//import com.api.apiExterno.ifood.dto.IfoodPedidoDetalheDTO;
//import com.api.business.PedidoService;
//import com.api.dto.ClientePdvDTO;
//import com.api.dto.requests.ItemCarrinhoRequest;
//import com.api.dto.requests.PedidoRequest;
//import com.api.eNum.TipoEntrega;
//import com.api.eNum.TipoVenda;
//import com.api.entity.Pedido;
//import com.api.entity.Produto;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.stereotype.Service;
//
//import java.math.BigDecimal;
//import java.util.ArrayList;
//import java.util.List;
//
//@Service
//public class IfoodPedidoService {
//
//    @Autowired
//    private PedidoService pedidoService;
//
//    public Pedido importarPedidoIfood(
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
//    ) {
//        PedidoRequest request = new PedidoRequest();
//        request.setCanalVenda(TipoVenda.IFOOD.name());
//        request.setTipoEntrega(tipoEntrega != null ? tipoEntrega : TipoEntrega.DELIVERY);
//        request.setCliente(cliente);
//        request.setSubtotal(subtotal);
//        request.setDesconto(desconto != null ? desconto : BigDecimal.ZERO);
//        request.setAcrescimo(taxaEntrega != null ? taxaEntrega : BigDecimal.ZERO);
//        request.setTotalFinal(totalFinal);
//        request.setFormaPagamento(formaPagamento);
//        request.setCodigoCupom(codigoCupom);
//        request.setItens(itens);
//
//        return pedidoService.criarPedidoInternoIfood(ifoodOrderId, request);
//    }
//
//    public Pedido importarPedidoDetalheIfood(IfoodPedidoDetalheDTO pedidoIfood) {
//        if (pedidoIfood == null || pedidoIfood.id() == null || pedidoIfood.id().isBlank()) {
//            throw new IllegalArgumentException("Pedido do iFood inválido ou sem campo 'id'.");
//        }
//
//        String ifoodOrderId = pedidoIfood.id().trim();
//
//        if (pedidoIfood.items() == null || pedidoIfood.items().isEmpty()) {
//            throw new IllegalArgumentException("Pedido iFood " + ifoodOrderId + " não possui itens.");
//        }
//
//        List<ItemCarrinhoRequest> itensConvertidos = new ArrayList<>();
//        BigDecimal somaItens = BigDecimal.ZERO;
//
//        for (IfoodPedidoDetalheDTO.ItemIfoodDTO item : pedidoIfood.items()) {
//            String externalCode = item.externalCode();
//            Produto produto = resolverProdutoAtivoPorCodigoExterno(externalCode);
//
//            boolean ehGranel = produto.getCodigoProduto() != null
//                    && produto.getCodigoProduto().equals(externalCode);
//
//            BigDecimal quantidade = item.quantity() != null ? item.quantity() : BigDecimal.ONE;
//            BigDecimal precoUnitario = item.unitPrice() != null ? item.unitPrice() : BigDecimal.ZERO;
//            BigDecimal totalItem = item.totalPrice() != null ? item.totalPrice() : BigDecimal.ZERO;
//
//            BigDecimal subTotalCalculado = totalItem.compareTo(BigDecimal.ZERO) > 0
//                    ? totalItem
//                    : (ehGranel
//                    ? precoUnitario.multiply(quantidade.divide(BigDecimal.valueOf(1000)))
//                    : precoUnitario.multiply(quantidade));
//
//            ItemCarrinhoRequest itemReq = new ItemCarrinhoRequest();
//            itemReq.setProdutoId(produto.getId());
//            itemReq.setNome(produto.getNome());
//            itemReq.setQuantidade(quantidade);
//            itemReq.setPreco(precoUnitario);
//            itemReq.setSubTotal(subTotalCalculado);
//            itemReq.setUnidade(ehGranel ? "KG" : "UN");
//            itemReq.setIsUnidade(!ehGranel);
//
//            itensConvertidos.add(itemReq);
//            somaItens = somaItens.add(subTotalCalculado);
//        }
//
//        IfoodPedidoDetalheDTO.TotalDTO totalDto = pedidoIfood.total();
//        BigDecimal frete = (totalDto != null && totalDto.deliveryFee() != null)
//                ? totalDto.deliveryFee()
//                : BigDecimal.ZERO;
//        BigDecimal beneficios = (totalDto != null && totalDto.benefits() != null)
//                ? totalDto.benefits()
//                : BigDecimal.ZERO;
//
//        BigDecimal subtotal = somaItens;
//        BigDecimal totalFinal = subtotal.add(frete).subtract(beneficios).max(BigDecimal.ZERO);
//
//        IfoodPedidoDetalheDTO.CustomerDTO customerDto = pedidoIfood.customer();
//        String clienteNome = (customerDto != null && customerDto.name() != null && !customerDto.name().isBlank())
//                ? customerDto.name()
//                : "Cliente iFood";
//
//        String telefone = (customerDto != null && customerDto.phone() != null && customerDto.phone().number() != null)
//                ? customerDto.phone().number()
//                : "";
//
//        TipoEntrega tipoEntrega = "TAKEOUT".equalsIgnoreCase(pedidoIfood.orderType())
//                ? TipoEntrega.RETIRADA
//                : TipoEntrega.DELIVERY;
//
//        IfoodPedidoDetalheDTO.AddressDTO addressDto =
//                (pedidoIfood.delivery() != null) ? pedidoIfood.delivery().deliveryAddress() : null;
//
//        String formaPagamento = "IFOOD_ONLINE";
//        if (pedidoIfood.payments() != null
//                && pedidoIfood.payments().methods() != null
//                && !pedidoIfood.payments().methods().isEmpty()
//                && pedidoIfood.payments().methods().get(0).method() != null) {
//            formaPagamento = pedidoIfood.payments().methods().get(0).method();
//        }
//        PedidoRequest request = new PedidoRequest();
//        request.setCanalVenda(TipoVenda.IFOOD.name());
//        request.setTipoEntrega(tipoEntrega);
//        request.setCliente(new ClientePdvDTO(
//                null,
//                clienteNome,
//                telefone,
//                0,
//                addressDto.postalCode(),
//                addressDto.streetName(),
//                addressDto.streetNumber(),
//                addressDto.complement(),
//                addressDto.neighborhood(),
//                "Recife"
//        ));
//        request.setSubtotal(subtotal);
//        request.setAcrescimo(frete);
//        request.setDesconto(beneficios);
//        request.setAcrescimo(BigDecimal.ZERO);
//        request.setTotalFinal(totalFinal);
//        request.setFormaPagamento(formaPagamento);
//        request.setItens(itensConvertidos);
//
//        return pedidoService.criarPedidoInternoIfood(ifoodOrderId, request);
//    }
//
//    private Produto resolverProdutoAtivoPorCodigoExterno(String externalCode) {
//        if (externalCode == null || externalCode.isBlank()) {
//            throw new IllegalArgumentException("Item do iFood veio sem externalCode.");
//        }
//
//        return null;
//    }
//}