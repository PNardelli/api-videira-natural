package com.api.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.annotation.Nullable;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "tb_item_venda")
public class ItemVenda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "venda_id")
    @JsonIgnore
    private Venda venda;

    @ManyToOne
    @JoinColumn(name = "produto_id")
    private Produto produto;

    @Column(name = "promocao_id")
    private Long promocaoId;

    @Column(name = "nome_produto")
    private String nomeProduto;

    @ManyToOne
    @JoinColumn(name = "produto_fornecedor_id")
    private ProdutoFornecedor produtoFornecedor;

    @Column(name = "quantidade", precision = 10, scale = 3)
    private BigDecimal quantidade;

    private BigDecimal precoUnitario;

    // Essencial para relatórios de margem/lucro precisos (guarda o custo da época da venda)
    private BigDecimal precoCustoUnitario;

    private BigDecimal subtotal;

    @Column(name = "data_criacao")
    private LocalDateTime dataCriacao = LocalDateTime.now();
}