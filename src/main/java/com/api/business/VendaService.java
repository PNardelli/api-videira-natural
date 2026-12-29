package com.api.business;

import com.api.apiExterno.email.EmailService;
import com.api.dto.ItemReciboDTO;
import com.api.dto.ProdutoFornecedorDTO;
import com.api.dto.VendaDTO;
import com.api.dto.requests.ItemCarrinhoRequest;
import com.api.dto.requests.ProdutoRequest;
import com.api.eNum.StatusItemPedido;
import com.api.eNum.StatusPedido;
import com.api.entity.*;
import com.api.repository.*;
import com.api.uteis.Util;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class VendaService {

    @Autowired
    private EstoqueService estoqueService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private Util util;

    @Autowired
    private VendaRepository vendaRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private ProdutoFornecedorRepository produtoFornecedorRepository;

    @Autowired
    private ProdutoFornecedorService produtoFornecedorService;

    @Autowired
    private PromocaoRepository promocaoRepository;

    @Autowired
    private ItemPedidoRepository itemPedidoRepository;

    @Autowired
    private PushNotificationService notificationService;

    @Transactional
    public Venda finalizarVenda(VendaDTO dto) {
        return estoqueService.processarNovaVenda(dto);
    }

    public List<ItemCarrinhoRequest> processarAdicao(String termo, Pageable pageable,
                                                     List<ItemCarrinhoRequest> carrinho,
                                                     Long codProduto,
                                                     Double peso) {

        ItemCarrinhoRequest itemParaAdicionar = new ItemCarrinhoRequest();

        // CASO A: BALANÇA (etiqueta)
        if (termo != null && termo.length() == 13 && termo.startsWith("2")) {
            ProdutoRequest p = produtoFornecedorService.recuperarProdutoGranel(termo, pageable);

            itemParaAdicionar.setProdutoId(p.getProdutoId());
            itemParaAdicionar.setNome(p.getNome());
            itemParaAdicionar.setPreco(p.getPrecoVenda());
            itemParaAdicionar.setUnidade(p.getUnidadeMedida().toString());
            itemParaAdicionar.setEstoque(p.getEstoque().toString());
            itemParaAdicionar.setQuantidade(p.getPesoComprado()); // peso da etiqueta

        } else if (termo != null && termo.length() >= 13 && termo.charAt(0) != '2') {
            // CASO B: Produto Industrializado EAN.
            List<ProdutoFornecedorDTO> p = produtoRepository.findByFlexivelComEstoqueValidade(termo);

            if (p == null || p.isEmpty()) return carrinho;

            BigDecimal somaTotal = BigDecimal.ZERO;
            if (p.size() > 1) {
                for (ProdutoFornecedorDTO pf : p) {
                    if (pf.getQuantidade() != null) {
                        somaTotal = somaTotal.add(pf.getQuantidade());
                    }
                }
            } else {
                somaTotal = p.get(0).getQuantidade() != null ? p.get(0).getQuantidade() : BigDecimal.ZERO;
            }

            itemParaAdicionar.setProdutoId(p.get(0).getProdutoId());
            itemParaAdicionar.setNome(p.get(0).getNome());
            itemParaAdicionar.setPreco(p.get(0).getPrecoVenda());
            itemParaAdicionar.setUnidade(p.get(0).getUnidadeMedida());
            itemParaAdicionar.setQuantidade(BigDecimal.ONE);

            Integer estoqueConvertidoParaUnidade = somaTotal.intValue();
            itemParaAdicionar.setEstoque(estoqueConvertidoParaUnidade.toString());

            // CASO C: Produto PROMOCAO.
        } else if (termo != null && termo.startsWith("PROMO")) {

            Promocao promocaoEncontrada = promocaoRepository.findByCodigoPromocaoAndAtivo(termo, true).orElse(null);

            if (promocaoEncontrada == null) {
                return carrinho;
            }

            itemParaAdicionar.setProdutoId(-promocaoEncontrada.getId());
            itemParaAdicionar.setPromocaoId(promocaoEncontrada.getId());
            itemParaAdicionar.setNome("[PROMOÇÂO] " + promocaoEncontrada.getNome());
            itemParaAdicionar.setPreco(promocaoEncontrada.getPrecoPromocional());
            itemParaAdicionar.setUnidade("UN");
            itemParaAdicionar.setQuantidade(BigDecimal.ONE);
            itemParaAdicionar.setEstoque(String.valueOf(promocaoEncontrada.getQuantidadeCombos()));

            // CASO D: FRONT (botão capturar peso ou sugestão)
        } else {
            List<ProdutoFornecedorDTO> produtoFornecedor = produtoFornecedorRepository.buscarGranelPorCodigoLoja(termo);

            if (produtoFornecedor == null || produtoFornecedor.isEmpty()) return carrinho;

            BigDecimal somaTotal = BigDecimal.ZERO;
            if (produtoFornecedor.size() > 1) {
                for (ProdutoFornecedorDTO pf : produtoFornecedor) {
                    if (pf.getQuantidade() != null) {
                        somaTotal = somaTotal.add(pf.getQuantidade());
                    }
                }
            } else {
                somaTotal = produtoFornecedor.get(0).getQuantidade() != null
                        ? produtoFornecedor.get(0).getQuantidade()
                        : BigDecimal.ZERO;
            }

            itemParaAdicionar.setProdutoId(produtoFornecedor.get(0).getProdutoId());
            itemParaAdicionar.setNome(produtoFornecedor.get(0).getNome());
            itemParaAdicionar.setPreco(produtoFornecedor.get(0).getPrecoVenda());
            itemParaAdicionar.setUnidade(produtoFornecedor.get(0).getUnidadeMedida());
            itemParaAdicionar.setEstoque(somaTotal.toString());

            if (peso != null) {
                itemParaAdicionar.setQuantidade(BigDecimal.valueOf(peso));
            } else {
                itemParaAdicionar.setQuantidade(BigDecimal.ZERO);
            }
        }

        // SUBTOTAL
        BigDecimal precoBase = itemParaAdicionar.getPreco() != null ? itemParaAdicionar.getPreco() : BigDecimal.ZERO;
        BigDecimal qtdBase = itemParaAdicionar.getQuantidade() != null ? itemParaAdicionar.getQuantidade() : BigDecimal.ZERO;
        BigDecimal subtotal = precoBase.multiply(qtdBase).setScale(2, RoundingMode.HALF_UP);
        itemParaAdicionar.setSubTotal(subtotal);

        // REGRA: UN -> soma | KG -> duplica
        if ("UN".equalsIgnoreCase(itemParaAdicionar.getUnidade())) {
            for (ItemCarrinhoRequest itemNoCarrinho : carrinho) {
                if (itemNoCarrinho.getProdutoId().equals(itemParaAdicionar.getProdutoId())) {

                    BigDecimal novaQtd = itemNoCarrinho.getQuantidade().add(BigDecimal.ONE);
                    itemNoCarrinho.setQuantidade(novaQtd);

                    BigDecimal precoItem = itemNoCarrinho.getPreco() != null ? itemNoCarrinho.getPreco() : BigDecimal.ZERO;
                    itemNoCarrinho.setSubTotal(precoItem.multiply(novaQtd).setScale(2, RoundingMode.HALF_UP));

                    return carrinho;
                }
            }
        }

        carrinho.add(itemParaAdicionar);
        return carrinho;
    }

    /**
     * PARTE DE VERIFICAR AS VENDAS PARA DASHBOARD
     */
    public List<Venda> listarHistoricoGeral(String termo) {
        return vendaRepository.buscarVendasGerais(termo);
    }

    @Transactional(readOnly = true)
    public List<Venda> pesquisarVendasPorIdOuCliente(String termo) {
        List<Venda> vendas = vendaRepository.pesquisarVendasPorIdOuCliente(termo);
        for (Venda v : vendas) {
            if (v.getItens() != null) {
                v.getItens().size();
            }
            if (v.getPagamentos() != null) {
                v.getPagamentos().size();
            }
        }
        return vendas;
    }

    @Transactional(readOnly = true)
    public List<Venda> listarVendasDoisDias(String termo) {
        if (!termo.isEmpty()) {
            return pesquisarVendasPorIdOuCliente(termo);
        }

        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        LocalDateTime inicio = hoje.atStartOfDay();
        LocalDateTime fim = hoje.plusDays(1).atStartOfDay();

        return vendaRepository.buscarVendaDia(termo, inicio, fim);
    }

    @Transactional
    public void cancelarVenda(Long id) {
        Venda venda = vendaRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Venda não encontrada com o ID: " + id));

        if (venda.getStatusPedido() == StatusPedido.CANCELADO) {
            return;
        }

        estoqueService.cancelamentoVendaEstornoEstoque(venda);
        venda.setStatusPedido(StatusPedido.CANCELADO);
        vendaRepository.save(venda);
    }

    @Transactional
    public Venda finalizarVendaPedido(Pedido pedido) {

        Venda venda = new Venda();

        // 1. Buscar itens reservados do pedido
        List<ItemPedido> itemPedidoList =
                itemPedidoRepository.findByPedidoIdAndStatusReserva(
                        pedido.getId(),
                        StatusItemPedido.RESERVADO
                );

        if (itemPedidoList.isEmpty()) {
            throw new RuntimeException("Não existem itens reservados para este pedido.");
        }

        // 2. Recuperar cliente
        Cliente cliente = clienteRepository.findById(pedido.getClienteId())
                .orElseThrow(() -> new RuntimeException("Cliente não encontrado."));

        // 3. GERAR COINS
        int coinsGeradas = pedido.getSubtotal().intValue();
        int videiraCoinsAtual = cliente.getVideiraSaldo();
        cliente.setVideiraSaldo(videiraCoinsAtual + coinsGeradas);
        clienteRepository.save(cliente);

        // 4. Montar os dados da venda
        venda.setCoinsGeradas(coinsGeradas);
        venda.setCliente(cliente);
        venda.setSubtotal(pedido.getSubtotal());
        venda.setDesconto(pedido.getDesconto());
        venda.setFrete(pedido.getValorFrete());
        venda.setTotal(pedido.getTotalFinal());
        venda.setPedido(pedido);
        venda.setCanalVenda(pedido.getCanalVenda());
        venda.setTipoEntrega(pedido.getTipoEntrega());
        venda.setEnderecoEntrega(cliente.getEndereco());
        venda.setCodigoCupom(pedido.getCodigoCupom());
        venda.setDataVenda(LocalDateTime.now());
        venda.setStatusPedido(StatusPedido.FINALIZADO);

        // 5. Depois de obter o ID
        Venda vendaSalva = vendaRepository.save(venda);

        // 6. Criar os itens da venda
        List<ItemVenda> itensVenda = new ArrayList<>();

        for (ItemPedido itemPedido : itemPedidoList) {
            ItemVenda itemVenda = new ItemVenda();

            BigDecimal precoUnitario = itemPedido.getProdutoFornecedor().getPrecoVenda();
            BigDecimal subtotalItem = itemPedido.getSubtotal() != null
                    ? itemPedido.getSubtotal().setScale(2, RoundingMode.HALF_UP)
                    : precoUnitario.multiply(itemPedido.getQuantidade()).setScale(2, RoundingMode.HALF_UP);

            itemVenda.setVenda(vendaSalva);
            itemVenda.setProduto(itemPedido.getProdutoFornecedor().getProduto());
            itemVenda.setNomeProduto(itemPedido.getNomeProduto());
            itemVenda.setQuantidade(itemPedido.getQuantidade());
            itemVenda.setPrecoUnitario(precoUnitario);
            itemVenda.setSubtotal(subtotalItem);
            itemVenda.setPrecoCustoUnitario(itemPedido.getPrecoUnitario());
            itemVenda.setDataCriacao(LocalDateTime.now());
            itemVenda.setProdutoFornecedor(itemPedido.getProdutoFornecedor());

            itensVenda.add(itemVenda);
            itemPedido.setStatusReserva(StatusItemPedido.CONCLUIDO);
        }

        // Pagamento
        List<PagamentoVenda> pagamentos = new ArrayList<>();
        if (pedido.getFormaPagamento() != null) {
            PagamentoVenda pagamentoVenda = new PagamentoVenda();
            pagamentoVenda.setTipo(pedido.getFormaPagamento());
            pagamentoVenda.setValor(vendaSalva.getTotal());
            pagamentoVenda.setParcela(1);
            pagamentoVenda.setVenda(vendaSalva);
            pagamentos.add(pagamentoVenda);
        }

        vendaSalva.setItens(itensVenda);
        vendaSalva.setPagamentos(pagamentos);

        // 7. Persistir itens da venda
        vendaRepository.save(vendaSalva);

        // 8. Atualizar itens do pedido
        itemPedidoRepository.saveAll(itemPedidoList);

        // 9. Enviar comprovante por e-mail se o cliente tiver e-mail cadastrado
        if (cliente.getEmail() != null && !cliente.getEmail().isBlank()) {
            String numeroPedido = pedido.getId() != null
                    ? pedido.getId().toString()
                    : vendaSalva.getId().toString();

            BigDecimal descontoVenda = vendaSalva.getDesconto() != null
                    ? vendaSalva.getDesconto()
                    : BigDecimal.ZERO;

            List<ItemReciboDTO> itensRecibo = itensVenda.stream()
                    .map(item -> new ItemReciboDTO(
                            item.getNomeProduto(),
                            formatarQuantidadeRecibo(item),
                            item.getPrecoUnitario(),
                            item.getSubtotal(),
                            descontoVenda
                    ))
                    .toList();

            String formaPagamentoTexto = pedido.getFormaPagamento() != null
                    ? pedido.getFormaPagamento().name()
                    : "Não informado";

            BigDecimal coinsBigDecimal = BigDecimal.valueOf(coinsGeradas);

            emailService.enviarReciboCompraEmail(
                    cliente.getEmail().trim(),
                    cliente.getNome(),
                    numeroPedido,
                    vendaSalva.getDataVenda(),
                    itensRecibo,
                    vendaSalva.getTotal(),
                    formaPagamentoTexto,
                    coinsBigDecimal,
                    descontoVenda
            );
        }

        return vendaSalva;
    }

    private String formatarQuantidadeRecibo(ItemVenda item) {
        if (item.getQuantidade() == null) return "-";

        String unidade = (item.getProduto() != null && item.getProduto().getUnidadeMedida() != null)
                ? item.getProduto().getUnidadeMedida().toString().trim().toUpperCase()
                : "";

        boolean ehUnidade = "UN".equals(unidade) || "UNIDADE".equals(unidade)
                || "PÇ".equals(unidade) || "PC".equals(unidade);

        BigDecimal qtd = item.getQuantidade();

        if (ehUnidade) {
            return qtd.setScale(0, RoundingMode.HALF_UP).toPlainString() + " un.";
        }

        // Granel salvo em kg (ex.: 0.08 kg -> 80g; 1.25 kg -> 1.25 kg)
        BigDecimal gramas = qtd.compareTo(BigDecimal.ONE) < 0
                ? qtd.multiply(BigDecimal.valueOf(1000))
                : qtd;

        if (gramas.compareTo(BigDecimal.valueOf(1000)) >= 0) {
            BigDecimal kg = gramas.divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP)
                    .stripTrailingZeros();
            return kg.toPlainString() + " kg";
        }

        return gramas.setScale(0, RoundingMode.HALF_UP).toPlainString() + "g";
    }

    private String formatarValorUnitarioRecibo(ItemVenda item) {
        Locale ptBr = new Locale("pt", "BR");
        NumberFormat moeda = NumberFormat.getCurrencyInstance(ptBr);

        BigDecimal preco = item.getPrecoUnitario() != null ? item.getPrecoUnitario() : BigDecimal.ZERO;
        String unidade = (item.getProduto() != null && item.getProduto().getUnidadeMedida() != null)
                ? item.getProduto().getUnidadeMedida().toString().trim().toUpperCase()
                : "";

        boolean ehUnidade = "UN".equals(unidade) || "UNIDADE".equals(unidade)
                || "PÇ".equals(unidade) || "PC".equals(unidade);

        if (ehUnidade) {
            return moeda.format(preco);
        }

        BigDecimal por100g = preco.divide(BigDecimal.TEN, 2, RoundingMode.HALF_UP);
        return moeda.format(por100g) + " / 100g";
    }
}