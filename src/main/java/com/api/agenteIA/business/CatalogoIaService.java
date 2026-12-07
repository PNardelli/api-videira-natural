package com.api.agenteIA.business;

import com.api.agenteIA.dto.ProdutoBotDTO;
import com.api.entity.Produto;
import com.api.entity.ProdutoFornecedor;
import com.api.repository.ProdutoRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CatalogoIaService {

    private final ProdutoRepository produtoRepository;
    private final Map<Long, String> descricoesPorId = new ConcurrentHashMap<>();

    public CatalogoIaService(ProdutoRepository produtoRepository) {
        this.produtoRepository = produtoRepository;
    }

    public List<ProdutoBotDTO> listarProdutosDisponiveis() {
        descricoesPorId.clear();
        return produtoRepository.findAll().stream()
                .filter(Objects::nonNull)
                .filter(Produto::isAtivo)
                .map(this::converterParaDto)
                .filter(dto -> dto.estoque() == null || dto.estoque() > 0)
                .toList();
    }

    public String obterDescricaoProduto(Long produtoId) {
        return descricoesPorId.getOrDefault(produtoId, "");
    }

    private ProdutoBotDTO converterParaDto(Produto produto) {
        List<ProdutoFornecedor> lotes = produto.getFornecedores() != null
                ? produto.getFornecedores()
                : Collections.emptyList();

        List<ProdutoFornecedor> lotesAtivos = lotes.stream()
                .filter(Objects::nonNull)
                .filter(pf -> pf.getProdutoAtivo() == null || Boolean.TRUE.equals(pf.getProdutoAtivo()))
                .toList();

        BigDecimal somaEstoque = lotesAtivos.stream()
                .map(ProdutoFornecedor::getQuantidade)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int estoqueInt = somaEstoque.compareTo(BigDecimal.ZERO) > 0
                ? somaEstoque.intValue()
                : 0;

        ProdutoFornecedor lotePromocao = lotesAtivos.stream()
                .filter(pf -> Boolean.TRUE.equals(pf.getEmPromocao()))
                .filter(pf -> pf.getValorPromocional() != null && pf.getValorPromocional().compareTo(BigDecimal.ZERO) > 0)
                .findFirst()
                .orElse(null);

        ProdutoFornecedor loteReferencia = lotePromocao != null
                ? lotePromocao
                : lotesAtivos.stream()
                .filter(pf -> pf.getPrecoVenda() != null && pf.getPrecoVenda().compareTo(BigDecimal.ZERO) > 0)
                .min(Comparator.comparing(ProdutoFornecedor::getPrecoVenda))
                .orElse(null);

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

        String categoriaNome = produto.getCategoria() != null && produto.getCategoria().getNome() != null
                ? produto.getCategoria().getNome()
                : "Produtos naturais";

        String img = firstNonBlank(
                loteReferencia != null ? loteReferencia.getImagemUrl() : null,
                produto.getImagemUrl()
        );

        String descricaoCombinada = mergeDescriptions(
                produto.getDescricao(),
                produto.getObservacao(),
                loteReferencia != null ? loteReferencia.getDescricao() : null,
                loteReferencia != null ? loteReferencia.getObservacao() : null
        );

        if (produto.getId() != null && !descricaoCombinada.isBlank()) {
            descricoesPorId.put(produto.getId(), descricaoCombinada);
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

    private String mergeDescriptions(String... partes) {
        if (partes == null) return "";
        return java.util.Arrays.stream(partes)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .collect(java.util.stream.Collectors.joining(" | "));
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return "";
    }
}