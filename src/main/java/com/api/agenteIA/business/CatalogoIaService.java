package com.api.agenteIA.business;

import com.api.agenteIA.dto.ProdutoBotDTO;
import com.api.entity.Produto;
import com.api.entity.ProdutoFornecedor;
import com.api.repository.ProdutoRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class CatalogoIaService {

    private final ProdutoRepository produtoRepository;
    private final Map<Long, String> descricoesPorId = new ConcurrentHashMap<>();

    public CatalogoIaService(ProdutoRepository produtoRepository) {
        this.produtoRepository = produtoRepository;
    }

    public List<ProdutoBotDTO> listarProdutosDisponiveis() {
        Map<Long, String> novoCache = new ConcurrentHashMap<>();

        List<ProdutoBotDTO> disponiveis = produtoRepository.findAll().stream()
                .filter(Objects::nonNull)
                .filter(Produto::isAtivo)
                .map(produto -> {
                    try {
                        return converterParaDto(produto, novoCache);
                    } catch (Exception e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();

        descricoesPorId.clear();
        descricoesPorId.putAll(novoCache);
        return disponiveis;
    }

    public String obterDescricaoProduto(Long produtoId) {
        if (produtoId == null) {
            return "";
        }

        String emCache = descricoesPorId.get(produtoId);
        if (emCache != null && !emCache.isBlank()) {
            return emCache;
        }

        return produtoRepository.findById(produtoId)
                .map(produto -> {
                    String desc = extrairDescricaoCombinada(produto, escolherLoteReferencia(produto));
                    if (!desc.isBlank()) {
                        descricoesPorId.put(produtoId, desc);
                    }
                    return desc;
                })
                .orElse("");
    }

    private ProdutoBotDTO converterParaDto(Produto produto, Map<Long, String> cacheDestino) {
        List<ProdutoFornecedor> lotesAtivos = listarLotesAtivos(produto);

        ProdutoFornecedor lotePromocao = buscarLotePromocao(lotesAtivos);
        ProdutoFornecedor loteReferencia = escolherLoteReferencia(produto, lotesAtivos, lotePromocao);

        BigDecimal precoOriginal = loteReferencia != null && loteReferencia.getPrecoVenda() != null
                ? loteReferencia.getPrecoVenda()
                : produto.getPrecoVenda();

        boolean emPromocao = lotePromocao != null;
        BigDecimal valorPromocional = emPromocao ? lotePromocao.getValorPromocional() : null;
        BigDecimal precoEfetivo = emPromocao ? valorPromocional : precoOriginal;

        String unidadeStr = (loteReferencia != null && loteReferencia.getUnidadeMedida() != null && !loteReferencia.getUnidadeMedida().isBlank())
                ? loteReferencia.getUnidadeMedida().trim().toUpperCase()
                : (produto.getUnidadeMedida() != null ? produto.getUnidadeMedida().name().toUpperCase() : "G");

        boolean vendaPorPeso = !("UN".equals(unidadeStr) || "UNIDADE".equals(unidadeStr) || "PÇ".equals(unidadeStr));

        BigDecimal somaEstoque = lotesAtivos.stream()
                .map(ProdutoFornecedor::getQuantidade)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int estoqueInt = 0;
        if (somaEstoque.compareTo(BigDecimal.ZERO) > 0) {
            if ("KG".equals(unidadeStr)) {
                estoqueInt = somaEstoque.multiply(BigDecimal.valueOf(1000)).intValue();
            } else if ("G".equals(unidadeStr) || "GRAMA".equals(unidadeStr) || "GRAMAS".equals(unidadeStr)) {
                estoqueInt = somaEstoque.intValue();
            } else {
                estoqueInt = Math.max(1, somaEstoque.intValue());
            }
        }

        String categoriaNome = produto.getCategoria() != null && produto.getCategoria().getNome() != null
                ? produto.getCategoria().getNome()
                : "Produtos naturais";

        String img = firstNonBlank(
                loteReferencia != null ? loteReferencia.getImagemUrl() : null,
                produto.getImagemUrl()
        );

        String descricaoCombinada = extrairDescricaoCombinada(produto, loteReferencia);
        if (produto.getId() != null && !descricaoCombinada.isBlank()) {
            cacheDestino.put(produto.getId(), descricaoCombinada);
        }

        return new ProdutoBotDTO(
                produto.getId(),
                produto.getNome(),
                categoriaNome,
                precoEfetivo,
                precoOriginal,
                emPromocao,
                valorPromocional,
                unidadeStr,
                estoqueInt,
                vendaPorPeso,
                img
        );
    }

    private List<ProdutoFornecedor> listarLotesAtivos(Produto produto) {
        List<ProdutoFornecedor> lotes = produto.getFornecedores() != null
                ? produto.getFornecedores()
                : Collections.emptyList();

        return lotes.stream()
                .filter(Objects::nonNull)
                .filter(pf -> pf.getProdutoAtivo() == null || Boolean.TRUE.equals(pf.getProdutoAtivo()))
                .toList();
    }

    private ProdutoFornecedor buscarLotePromocao(List<ProdutoFornecedor> lotesAtivos) {
        return lotesAtivos.stream()
                .filter(pf -> Boolean.TRUE.equals(pf.getEmPromocao()))
                .filter(pf -> pf.getValorPromocional() != null && pf.getValorPromocional().compareTo(BigDecimal.ZERO) > 0)
                .findFirst()
                .orElse(null);
    }

    private ProdutoFornecedor escolherLoteReferencia(Produto produto) {
        List<ProdutoFornecedor> lotesAtivos = listarLotesAtivos(produto);
        return escolherLoteReferencia(produto, lotesAtivos, buscarLotePromocao(lotesAtivos));
    }

    private ProdutoFornecedor escolherLoteReferencia(
            Produto produto,
            List<ProdutoFornecedor> lotesAtivos,
            ProdutoFornecedor lotePromocao
    ) {
        if (lotePromocao != null) {
            return lotePromocao;
        }
        return lotesAtivos.stream()
                .filter(pf -> pf.getPrecoVenda() != null && pf.getPrecoVenda().compareTo(BigDecimal.ZERO) > 0)
                .min(Comparator.comparing(ProdutoFornecedor::getPrecoVenda))
                .orElse(null);
    }

    private String extrairDescricaoCombinada(Produto produto, ProdutoFornecedor loteReferencia) {
        return mergeDescriptions(
                produto.getDescricao(),
                produto.getObservacao(),
                loteReferencia != null ? loteReferencia.getDescricao() : null,
                loteReferencia != null ? loteReferencia.getObservacao() : null
        );
    }

    private String mergeDescriptions(String... partes) {
        if (partes == null) return "";
        return Arrays.stream(partes)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .collect(Collectors.joining(" | "));
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return "";
    }
}