package br.com.oficina.osservice.saga.application;

import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.shared.config.SagaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

/**
 * Vence os prazos das sagas. Cada saga é tratada na sua própria transação: se uma resposta alterou a mesma saga ao
 * mesmo tempo, a versão otimista faz esta tentativa voltar atrás e a saga é reavaliada no próximo ciclo.
 */
@Service
public class SagaTimeoutHandler {
    private static final Logger LOG = LoggerFactory.getLogger(SagaTimeoutHandler.class);

    private final SagaRepositoryPort sagas;
    private final SagaOrchestrator orchestrator;
    private final TransactionTemplate transactions;
    private final SagaProperties properties;
    private final Clock clock;

    public SagaTimeoutHandler(SagaRepositoryPort sagas, SagaOrchestrator orchestrator,
                              TransactionTemplate transactions, SagaProperties properties, Clock clock) {
        this.sagas = sagas;
        this.orchestrator = orchestrator;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    /** Um ciclo do verificador; devolve quantas sagas vencidas foram tratadas. */
    @SuppressWarnings("PMD.AvoidCatchingGenericException") // uma saga com erro não pode travar as outras
    public int handleOverdue() {
        var overdue = sagas.findOverdue(clock.instant(), properties.timeoutScanBatchSize());
        var handled = 0;
        for (var sagaId : overdue) {
            try {
                transactions.executeWithoutResult(status -> orchestrator.handleTimeout(sagaId));
                handled++;
            } catch (OptimisticLockingFailureException e) {
                LOG.info("Saga {} alterada por outra transação durante o prazo; fica para o próximo ciclo", sagaId);
            } catch (RuntimeException e) {
                LOG.error("Falha ao tratar o prazo da saga {}", sagaId, e);
            }
        }
        return handled;
    }
}
