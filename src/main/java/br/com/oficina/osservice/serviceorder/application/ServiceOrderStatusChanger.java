package br.com.oficina.osservice.serviceorder.application;

import br.com.oficina.osservice.messaging.application.port.out.DomainEventPublisher;
import br.com.oficina.osservice.messaging.domain.contract.OrdemServicoStatusAlterado;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderNotificationPort;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Ponto único para gravar uma OS cujo status pode ter mudado, usado pelo atendimento e pelo orquestrador da saga
 * (plano 04.4): salva, registra quanto tempo a OS ficou no status anterior, publica {@code OrdemServicoStatusAlterado}
 * (via outbox, na mesma transação) e envia o e-mail ao cliente. Sem mudança de status, só salva.
 */
@Component
public class ServiceOrderStatusChanger {
    private static final int MIN_HISTORY_ENTRIES_FOR_DURATION = 2;

    private final ServiceOrderRepositoryPort serviceOrders;
    private final ServiceOrderNotificationPort notifications;
    private final BusinessMetrics metrics;
    private final DomainEventPublisher events;
    private final Clock clock;

    public ServiceOrderStatusChanger(ServiceOrderRepositoryPort serviceOrders,
                                     ServiceOrderNotificationPort notifications, BusinessMetrics metrics,
                                     DomainEventPublisher events, Clock clock) {
        this.serviceOrders = serviceOrders;
        this.notifications = notifications;
        this.metrics = metrics;
        this.events = events;
        this.clock = clock;
    }

    /** @param previousStatus status antes da operação; {@code null} na abertura da OS */
    public ServiceOrder save(ServiceOrder order, ServiceOrderStatus previousStatus) {
        var saved = serviceOrders.save(order);
        if (Objects.equals(previousStatus, saved.getStatus())) {
            return saved;
        }
        if (previousStatus != null) {
            recordPreviousStatusDuration(saved);
        }
        events.publish("os-" + saved.getId(), new OrdemServicoStatusAlterado(
                saved.getId(),
                saved.getCode(),
                previousStatus == null ? null : previousStatus.name(),
                saved.getStatus().name(),
                saved.getStatusReason(),
                clock.instant()));
        notifications.notifyStatusChanged(saved);
        return saved;
    }

    /**
     * Métrica do dashboard "tempo médio por status": quanto tempo a OS ficou no status anterior, comparando as duas
     * últimas entradas do histórico.
     */
    private void recordPreviousStatusDuration(ServiceOrder order) {
        var history = order.getHistory();
        if (history.size() < MIN_HISTORY_ENTRIES_FOR_DURATION) {
            return;
        }
        var previous = history.get(history.size() - 2);
        var current = history.get(history.size() - 1);
        var zone = ZoneId.systemDefault();
        var elapsed = Duration.between(previous.getChangedAt().atZone(zone), current.getChangedAt().atZone(zone));
        metrics.recordServiceOrderStatusDuration(previous.getStatus(), elapsed);
    }
}
