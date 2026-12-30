package com.api.config;

import com.api.repository.AlertaResolvidoRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
public class AlertaCleanupJob {

    private static final ZoneId ZONE_BR = ZoneId.of("America/Sao_Paulo");

    private final AlertaResolvidoRepository repository;

    public AlertaCleanupJob(AlertaResolvidoRepository repository) {
        this.repository = repository;
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "America/Sao_Paulo")
    @Transactional
    public void limparAlertasAntigos() {
        LocalDateTime limite = LocalDateTime.now(ZONE_BR).minusDays(2);
        repository.deletarMaisAntigosQue(limite);
    }
}
