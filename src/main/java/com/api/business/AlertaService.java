package com.api.business;

import com.api.dto.AlertaDTO;
import com.api.dto.relatorio.PainelVendasDTO;
import com.api.eNum.StatusPedido;
import com.api.entity.AlertaResolvido;
import com.api.entity.MensalidadeSistema;
import com.api.entity.Pedido;
import com.api.repository.AlertaResolvidoRepository;
import com.api.repository.ClienteRepository;
import com.api.repository.FaturamentoMensalRepository;
import com.api.repository.PedidoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AlertaService {

    private static final ZoneId ZONE_BR = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal TETO_MAQUINA_MENSAL_PADRAO = new BigDecimal("9166.00");

    private final FinanceiroService financeiroService;
    private final FaturamentoMensalRepository faturamentoRepository;
    private final RelatorioVendasService relatorioVendasService;
    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final AlertaResolvidoRepository alertaResolvidoRepository;

    public AlertaService(
            FinanceiroService financeiroService,
            FaturamentoMensalRepository faturamentoRepository,
            RelatorioVendasService relatorioVendasService,
            PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            AlertaResolvidoRepository alertaResolvidoRepository
    ) {
        this.financeiroService = financeiroService;
        this.faturamentoRepository = faturamentoRepository;
        this.relatorioVendasService = relatorioVendasService;
        this.pedidoRepository = pedidoRepository;
        this.clienteRepository = clienteRepository;
        this.alertaResolvidoRepository = alertaResolvidoRepository;
    }

    @Transactional(readOnly = true)
    public List<AlertaDTO> listarTodosAlertas() {
        List<AlertaDTO> alertas = new ArrayList<>();
        LocalDate hoje = LocalDate.now(ZONE_BR);
        Set<String> resolvidos = alertaResolvidoRepository.buscarTodosIdsResolvidos();

        adicionarAlertaClientesNovos(alertas, hoje, resolvidos);
        adicionarAlertaPedidosPagarLoja(alertas, resolvidos);
        adicionarAlertaPedidosPagosRecentes(alertas, hoje, resolvidos);
        adicionarAlertaMensalidade(alertas, hoje, resolvidos);
        adicionarAlertaLimiteMaquina(alertas, hoje, resolvidos);

        return alertas;
    }

    @Transactional
    public void resolverAlertas(List<String> ids) {
        if (ids == null || ids.isEmpty()) return;

        LocalDateTime agora = LocalDateTime.now(ZONE_BR);
        for (String id : ids) {
            if (id == null || id.isBlank()) continue;
            if (!alertaResolvidoRepository.existsByAlertaId(id)) {
                alertaResolvidoRepository.save(new AlertaResolvido(id, agora));
            }
        }
    }

    private void adicionarAlertaClientesNovos(List<AlertaDTO> alertas, LocalDate hoje, Set<String> resolvidos) {
        long novosHoje = clienteRepository.contarCadastradosNoDia(hoje.toString());

        if (novosHoje > 0) {
            String idAlerta = "NOVO_CLIENTE_" + hoje + "_QTD_" + novosHoje;
            alertas.add(new AlertaDTO(
                    idAlerta,
                    "NOVO_CLIENTE",
                    "INFO",
                    "Novos clientes hoje",
                    novosHoje + " cliente(s) cadastrado(s) hoje na Videira Natural.",
                    "Clientes",
                    "hoje",
                    "/clientes",
                    resolvidos.contains(idAlerta)
            ));
        }
    }

    private void adicionarAlertaPedidosPagarLoja(List<AlertaDTO> alertas, Set<String> resolvidos) {
        List<Long> ids = pedidoRepository.buscarIdsPorEtapaEFormasPagamento(
                StatusPedido.EM_PREPARACAO,
                List.of("PAGAR_NA_LOJA", "PAGAMENTO_NA_LOJA")
        );

        if (ids != null && !ids.isEmpty()) {
            String assinaturaIds = ids.stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining("-"));
            String idAlerta = "PEDIDO_PAGAR_LOJA_" + assinaturaIds;

            alertas.add(new AlertaDTO(
                    idAlerta,
                    "PEDIDO_PAGAR_LOJA",
                    "WARN",
                    "Pedido em preparo (Pagamento na Loja)",
                    ids.size() + " pedido(s) em preparação aguardando recebimento no balcão.",
                    "Pedidos",
                    "agora",
                    "/pedidos",
                    resolvidos.contains(idAlerta)
            ));
        }
    }

    private void adicionarAlertaPedidosPagosRecentes(List<AlertaDTO> alertas, LocalDate hoje, Set<String> resolvidos) {
        LocalDateTime desde = hoje.atStartOfDay();
        List<Pedido> pagosRecentes = pedidoRepository.buscarRecentesPorEtapa(StatusPedido.PAGO, desde);

        if (pagosRecentes == null || pagosRecentes.isEmpty()) return;

        pagosRecentes.stream()
                .limit(5)
                .forEach(pedido -> {
                    String idAlerta = "PEDIDO_" + pedido.getId() + "_PAGO";
                    alertas.add(new AlertaDTO(
                            idAlerta,
                            "PEDIDO_PAGO",
                            "INFO",
                            "Pedido #" + pedido.getId() + " foi PAGO",
                            "Pagamento confirmado — pronto para seguir para separação.",
                            "Pedidos",
                            "hoje",
                            "/pedidos",
                            resolvidos.contains(idAlerta)
                    ));
                });
    }

    private void adicionarAlertaMensalidade(List<AlertaDTO> alertas, LocalDate hoje, Set<String> resolvidos) {
        List<MensalidadeSistema> mensalidades = financeiroService.listarMensalidadesAno(hoje.getYear());
        if (mensalidades == null || mensalidades.isEmpty()) return;

        long qtdAtrasadas = 0;
        MensalidadeSistema proximaVencendo = null;
        long menorDias = Long.MAX_VALUE;

        for (MensalidadeSistema m : mensalidades) {
            if (Boolean.TRUE.equals(m.getPago()) || m.getDataVencimento() == null) continue;

            long dias = ChronoUnit.DAYS.between(hoje, m.getDataVencimento());
            if (dias < 0) {
                qtdAtrasadas++;
            } else if (dias <= 5 && dias < menorDias) {
                menorDias = dias;
                proximaVencendo = m;
            }
        }

        if (qtdAtrasadas > 0) {
            String idAlerta = "MENSALIDADE_ATRASO_" + hoje.getYear();
            alertas.add(new AlertaDTO(
                    idAlerta,
                    "MENSALIDADE",
                    "CRITICAL",
                    "Mensalidade do sistema em atraso",
                    "Há " + qtdAtrasadas + " mensalidade(s) em aberto fora do prazo.",
                    "Financeiro",
                    "atraso",
                    "/financeiro",
                    resolvidos.contains(idAlerta)
            ));
        } else if (proximaVencendo != null) {
            String idAlerta = "MENSALIDADE_VENCENDO_" + proximaVencendo.getMes() + "_" + hoje.getYear();
            alertas.add(new AlertaDTO(
                    idAlerta,
                    "MENSALIDADE",
                    menorDias <= 2 ? "CRITICAL" : "WARN",
                    "Mensalidade próxima do vencimento",
                    "Mensalidade vence em " + menorDias + " dia(s).",
                    "Financeiro",
                    menorDias + "d",
                    "/financeiro",
                    resolvidos.contains(idAlerta)
            ));
        }
    }

    private void adicionarAlertaLimiteMaquina(List<AlertaDTO> alertas, LocalDate hoje, Set<String> resolvidos) {
        YearMonth ym = YearMonth.from(hoje);
        BigDecimal totalCartaoMes = obterTotalCartaoMesAtual(ym.getYear(), ym.getMonthValue(), ym);

        BigDecimal percentual = totalCartaoMes
                .multiply(BigDecimal.valueOf(100))
                .divide(TETO_MAQUINA_MENSAL_PADRAO, 0, RoundingMode.HALF_UP);

        if (percentual.compareTo(BigDecimal.valueOf(80)) >= 0) {
            boolean estourado = percentual.compareTo(BigDecimal.valueOf(100)) >= 0;
            String idAlerta = "LIMITE_MAQUINA_" + ym;

            alertas.add(new AlertaDTO(
                    idAlerta,
                    "LIMITE_MAQUINA",
                    estourado ? "CRITICAL" : "WARN",
                    estourado ? "Teto da maquininha atingido" : "Maquininha chegando no limite",
                    "Débito + Crédito em " + percentual + "% do teto mensal (" + ym + ").",
                    "Financeiro",
                    "mês",
                    "/financeiro",
                    resolvidos.contains(idAlerta)
            ));
        }
    }

    private BigDecimal obterTotalCartaoMesAtual(int ano, int mes, YearMonth ym) {
        if (faturamentoRepository.findByAnoAndMes(ano, mes).isPresent()) {
            return BigDecimal.ZERO;
        }

        PainelVendasDTO painel = relatorioVendasService.gerarRelatorio(
                "PERSONALIZADO",
                ym.atDay(1),
                ym.atEndOfMonth()
        );

        if (painel == null || painel.getFormasPagamento() == null) {
            return BigDecimal.ZERO;
        }

        BigDecimal debito = BigDecimal.ZERO;
        BigDecimal credito = BigDecimal.ZERO;

        for (PainelVendasDTO.FormaPagamentoDTO fp : painel.getFormasPagamento()) {
            String forma = fp.getFormaPagamento() != null
                    ? fp.getFormaPagamento().toUpperCase(Locale.ROOT)
                    : "";
            BigDecimal valor = fp.getValor() != null ? fp.getValor() : BigDecimal.ZERO;

            if (forma.contains("DEBIT")) {
                debito = debito.add(valor);
            } else if (forma.contains("CRED")) {
                credito = credito.add(valor);
            }
        }

        return debito.add(credito);
    }
}