package com.api.controller;

import com.api.entity.ContaPagar;
import com.api.repository.ContaPagarRepository;
import com.google.common.graph.Network;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/financeiro/contas-a-pagar")
public class ContaPagarController {

    private final ContaPagarRepository repository;

    public ContaPagarController(ContaPagarRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<ContaPagar> listar(
            @RequestParam int ano,
            @RequestParam int mes
    ) {
        YearMonth ym = YearMonth.of(ano, mes);
        return repository.buscarParaMesComRolagem(ym.atDay(1), ym.atEndOfMonth());
    }

    @GetMapping("/recorrentes")
    public List<ContaPagar> recorrentes() {
        return repository.findByRecorrenciaNotOrderByFornecedorAsc("UNICA");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContaPagar criar(@RequestBody ContaPagar conta) {
        conta.setId(null);
        if (conta.isPago() && conta.getDataPagamento() == null) {
            conta.setDataPagamento(LocalDate.now());
        }
        return repository.save(conta);
    }

    @PutMapping("/{id}")
    public ContaPagar atualizar(
            @PathVariable Long id,
            @RequestBody ContaPagar payload
    ) {
        ContaPagar conta = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        conta.setFornecedor(payload.getFornecedor());
        conta.setVencimento(payload.getVencimento());
        conta.setValor(payload.getValor());
        conta.setTipo(payload.getTipo());
        conta.setRecorrencia(payload.getRecorrencia());
        conta.setChavePix(payload.getChavePix());
        conta.setLinhaDigitavel(payload.getLinhaDigitavel());
        conta.setBoletoUrl(payload.getBoletoUrl());
        conta.setBoletoMime(payload.getBoletoMime());
        conta.setPago(payload.isPago());
        conta.setDataPagamento(payload.isPago()
                ? (conta.getDataPagamento() != null ? conta.getDataPagamento() : LocalDate.now())
                : null);

        return repository.save(conta);
    }

    @PatchMapping("/{id}/pago")
    public ContaPagar marcarPago(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body
    ) {
        ContaPagar conta = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean pago = Boolean.TRUE.equals(body.get("pago"));
        conta.setPago(pago);
        conta.setDataPagamento(pago ? LocalDate.now() : null);
        return repository.save(conta);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        repository.deleteById(id);
    }
}