package com.api.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "tb_compras")
@Setter
@Getter
public class Compra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime dataHora = LocalDateTime.now();

    private String identificadorNota = "SEM NOTA";

    @ManyToOne
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    private String status = "PENDENTE"; // PENDENTE, PARCIAL, RECEBIDA

    private LocalDate previsaoEntrega; // Nova previsão
    private LocalDate dataEntrega;     // Data em que foi efetivamente entregue

    @OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemCompra> itens;

    @Column(precision = 12, scale = 2)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    public void recalcularValorTotal() {
        if (itens == null || itens.isEmpty()) {
            this.valorTotal = BigDecimal.ZERO;
            return;
        }

        BigDecimal total = itens.stream()
                .map(item -> {
                    BigDecimal qtd = item.getQuantidade() != null ? item.getQuantidade() : BigDecimal.ZERO;
                    BigDecimal unit = item.getValorUnitario() != null
                            ? BigDecimal.valueOf(item.getValorUnitario())
                            : BigDecimal.ZERO;
                    return qtd.multiply(unit);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        this.valorTotal = total.setScale(2, RoundingMode.HALF_UP);
    }

    @Transient
    public double getValorTotalCalculado() {
        if (itens == null || itens.isEmpty()) return 0.0;
        return itens.stream()
                .mapToDouble(i -> {
                    double qtd = i.getQuantidade() != null ? i.getQuantidade().doubleValue() : 0.0;
                    double vlr = i.getValorUnitario() != null ? i.getValorUnitario() : 0.0;
                    return qtd * vlr;
                })
                .sum();
    }

}