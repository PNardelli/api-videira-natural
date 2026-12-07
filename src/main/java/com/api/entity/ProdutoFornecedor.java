package com.api.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "tb_produto_fornecedor")
public class ProdutoFornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "produto_id")
    private Produto produto;

    @Column(name = "nome_produto_historico")
    private String nomeProduto;

    @ManyToOne
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    private LocalDateTime dataEntrada;
    private BigDecimal precoCompra;
    private BigDecimal precoVenda;
    private LocalDate dataValidade;
    private String dataValidadeDias;

    @Column(name = "unidade_medida")
    private String unidadeMedida;

    @Column(name = "quantidade", precision = 10, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "estoque_minimo", precision = 10, scale = 3)
    private BigDecimal estoqueMinimo;

    private Boolean produtoAtivo;

    @Column(name = "em_promocao")
    private Boolean emPromocao = false;

    @Column(name = "valor_promocional", precision = 14, scale = 2)
    private BigDecimal valorPromocional;

    @Column(name = "imagem_url")
    private String imagemUrl;

    private String descricao;
    private String observacao;

    @Column (name = "destaque_da_semana")
    private Boolean destaqueSemana = false;
}
