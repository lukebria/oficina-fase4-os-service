package br.com.oficina.osservice.saga.application;

import br.com.oficina.osservice.messaging.application.port.in.SagaReplyHandler;
import br.com.oficina.osservice.messaging.application.port.out.SagaCommandPublisher;
import br.com.oficina.osservice.messaging.domain.MessageCatalog;
import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.contract.CustomerInfo;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import br.com.oficina.osservice.messaging.domain.contract.VehicleInfo;
import br.com.oficina.osservice.saga.application.port.in.StartSagaUseCase;
import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.saga.domain.OrderUpdate;
import br.com.oficina.osservice.saga.domain.OrderView;
import br.com.oficina.osservice.saga.domain.SagaDecision;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry.Kind;
import br.com.oficina.osservice.saga.domain.SagaInstance;
import br.com.oficina.osservice.saga.domain.SagaState;
import br.com.oficina.osservice.saga.domain.SagaTimeouts;
import br.com.oficina.osservice.serviceorder.application.ServiceOrderStatusChanger;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.config.SagaProperties;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import br.com.oficina.osservice.shared.observability.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Orquestrador da saga (plano 04.4). Carrega a saga e a OS, pede a decisão à máquina de estados
 * ({@link SagaInstance}) e a aplica: muda a OS, envia os comandos pelo outbox e grava a linha do tempo. Roda sempre
 * dentro da transação de quem chamou (abertura da OS, consumo da resposta ou verificação de prazo), então tudo é
 * confirmado ou desfeito junto.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class SagaOrchestrator implements StartSagaUseCase, SagaReplyHandler {
    private static final Logger LOG = LoggerFactory.getLogger(SagaOrchestrator.class);

    private final SagaRepositoryPort sagas;
    private final ServiceOrderRepositoryPort serviceOrders;
    private final ServiceOrderStatusChanger statusChanger;
    private final SagaCommandPublisher commands;
    private final BusinessMetrics metrics;
    private final SagaTimeouts timeouts;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public SagaOrchestrator(SagaRepositoryPort sagas, ServiceOrderRepositoryPort serviceOrders,
                            ServiceOrderStatusChanger statusChanger, SagaCommandPublisher commands,
                            BusinessMetrics metrics, SagaProperties properties, Clock clock) {
        this.sagas = sagas;
        this.serviceOrders = serviceOrders;
        this.statusChanger = statusChanger;
        this.commands = commands;
        this.metrics = metrics;
        this.timeouts = properties.toDomain();
        this.clock = clock;
    }

    @Override
    public UUID start(ServiceOrder order) {
        var now = clock.instant();
        var start = SagaInstance.start(UUID.randomUUID(), view(order), CorrelationId.currentOrNew(), now, timeouts);
        apply(start.saga(), order, start.decision(), now, null, SagaState.RUNNING, start.saga().getStep().name());
        metrics.recordSagaStarted();
        LOG.info("Saga {} iniciada para a OS {}", start.saga().getId(), order.getCode());
        return start.saga().getId();
    }

    @Override
    public void handle(MessageMetadata metadata, ReplyPayload reply) {
        var type = MessageCatalog.typeName(reply);
        var found = sagas.findById(metadata.sagaId());
        if (found.isEmpty()) {
            metrics.recordSagaReplyIgnored(type);
            LOG.warn("Resposta {} para uma saga inexistente ({}); ignorada", type, metadata.sagaId());
            return;
        }
        var saga = found.get();
        var stateBefore = saga.getState();
        var stepBefore = saga.getStep().name();
        var order = loadOrder(saga);
        var now = clock.instant();
        var decision = saga.onReply(reply, view(order), now, timeouts);

        if (decision.isIgnored()) {
            metrics.recordSagaReplyIgnored(type);
            LOG.info("Saga {}: resposta {} ignorada ({})", saga.getId(), type, decision.ignoredReason());
            sagas.appendHistory(saga.getId(), java.util.List.of(
                    new SagaHistoryEntry(Kind.REPLY_IGNORED, type, decision.ignoredReason(), now)));
            return;
        }
        var received = new SagaHistoryEntry(Kind.REPLY_RECEIVED, type, null, now);
        apply(saga, order, decision, now, received, stateBefore, stepBefore);
    }

    /** Verifica o prazo de uma saga (chamado pelo {@link SagaTimeoutHandler}, uma transação por saga). */
    public void handleTimeout(UUID sagaId) {
        var found = sagas.findById(sagaId);
        if (found.isEmpty()) {
            return;
        }
        var saga = found.get();
        var stateBefore = saga.getState();
        var stepBefore = saga.getStep().name();
        var now = clock.instant();
        var decision = saga.onTimeout(now, timeouts);
        if (decision.isEmpty()) {
            return;
        }
        metrics.recordSagaTimeout(stepBefore);
        LOG.warn("Saga {}: prazo vencido em {}", saga.getId(), stepBefore);
        apply(saga, loadOrder(saga), decision, now, null, stateBefore, stepBefore);
    }

    @SuppressWarnings("java:S107")
    private void apply(SagaInstance saga, ServiceOrder order, SagaDecision decision, Instant now,
                       SagaHistoryEntry first, SagaState stateBefore, String stepBefore) {
        if (!decision.orderUpdates().isEmpty()) {
            var previousStatus = order.getStatus();
            decision.orderUpdates().forEach(update -> applyUpdate(order, update));
            statusChanger.save(order, previousStatus);
        }
        var entries = new ArrayList<SagaHistoryEntry>();
        if (first != null) {
            entries.add(first);
        }
        entries.addAll(decision.history());
        for (var command : decision.commands()) {
            commands.send(saga.getId(), saga.getCorrelationId(), command);
            entries.add(new SagaHistoryEntry(Kind.COMMAND_SENT, MessageCatalog.typeName(command), null, now));
        }
        sagas.save(saga);
        sagas.appendHistory(saga.getId(), entries);
        recordOutcome(saga, stateBefore, stepBefore, now);
    }

    private void recordOutcome(SagaInstance saga, SagaState stateBefore, String stepBefore, Instant now) {
        if (stateBefore == SagaState.RUNNING && saga.getState() == SagaState.COMPENSATING) {
            metrics.recordSagaCompensationStarted(stepBefore);
            LOG.warn("Saga {}: compensação iniciada ({})", saga.getId(), saga.getFailureReason());
        }
        if (!stateBefore.isFinished() && saga.getState().isFinished()) {
            metrics.recordSagaFinished(saga.getState().name(), Duration.between(saga.getCreatedAt(), now));
            if (saga.getState() == SagaState.FAILED) {
                LOG.error("Saga {} falhou: {}", saga.getId(), saga.getFailureReason());
            } else {
                LOG.info("Saga {} encerrada como {}", saga.getId(), saga.getState());
            }
        }
    }

    private static void applyUpdate(ServiceOrder order, OrderUpdate update) {
        switch (update) {
            case OrderUpdate.StartDiagnosis() -> order.startDiagnosis();
            case OrderUpdate.RegisterDiagnosis(var diagnosis) -> order.registerDiagnosis(diagnosis);
            case OrderUpdate.RegisterBudget(var budgetId, var total) -> order.registerBudget(budgetId, total);
            case OrderUpdate.ApproveBudget() -> order.approveBudget();
            case OrderUpdate.RegisterPayment(var paymentStatus) -> order.registerPayment(paymentStatus);
            case OrderUpdate.StartExecution() -> order.startExecution();
            case OrderUpdate.FinishExecution() -> order.finishExecution();
            case OrderUpdate.RejectBudget(var reason) -> order.rejectBudget(reason);
            case OrderUpdate.Cancel(var reason) -> order.cancel(reason);
        }
    }

    private ServiceOrder loadOrder(SagaInstance saga) {
        return serviceOrders.findById(saga.getServiceOrderId())
                .orElseThrow(() -> new IllegalStateException("OS " + saga.getServiceOrderId() + " da saga "
                        + saga.getId() + " não existe"));
    }

    static OrderView view(ServiceOrder order) {
        var vehicle = order.getVehicle();
        var customer = order.getCustomer();
        return new OrderView(order.getId(), order.getCode(), order.getStatus(),
                new VehicleInfo(vehicle.getPlate(), vehicle.getBrand(), vehicle.getModel(),
                        vehicle.getManufacturingYear()),
                new CustomerInfo(customer.getId(), customer.getName(), customer.getDocument(), customer.getEmail()),
                order.getCustomerNotes());
    }
}
