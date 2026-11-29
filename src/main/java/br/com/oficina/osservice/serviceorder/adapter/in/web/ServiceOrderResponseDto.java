package br.com.oficina.osservice.serviceorder.adapter.in.web;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrderStatusHistory;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

public record ServiceOrderResponseDto(
        Long id,
        String code,
        ServiceOrderStatus status,
        String statusReason,
        CustomerView customer,
        VehicleView vehicle,
        String customerNotes,
        String diagnosis,
        BudgetView budget,
        List<HistoryView> history,
        OffsetDateTime approvedAt,
        OffsetDateTime startedAt,
        OffsetDateTime finalizedAt,
        OffsetDateTime deliveredAt,
        OffsetDateTime cancelledAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static ServiceOrderResponseDto from(ServiceOrder order) {
        return new ServiceOrderResponseDto(
                order.getId(),
                order.getCode(),
                order.getStatus(),
                order.getStatusReason(),
                new CustomerView(
                        order.getCustomer().getId(),
                        order.getCustomer().getName(),
                        order.getCustomer().getDocument()
                ),
                new VehicleView(
                        order.getVehicle().getId(),
                        order.getVehicle().getPlate(),
                        order.getVehicle().getBrand(),
                        order.getVehicle().getModel(),
                        order.getVehicle().getManufacturingYear()
                ),
                order.getCustomerNotes(),
                order.getDiagnosis(),
                BudgetView.from(order),
                historyOf(order),
                order.getApprovedAt(),
                order.getStartedAt(),
                order.getFinalizedAt(),
                order.getDeliveredAt(),
                order.getCancelledAt(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    static List<HistoryView> historyOf(ServiceOrder order) {
        return order.getHistory().stream()
                .sorted(Comparator.comparing(
                        ServiceOrderStatusHistory::getChangedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .map(HistoryView::from)
                .toList();
    }

    public record CustomerView(Long id, String name, String document) {}
    public record VehicleView(Long id, String plate, String brand, String model, Integer manufacturingYear) {}

    /** Resumo do orçamento/pagamento recebido do Billing Service (o detalhe dos itens fica lá). */
    public record BudgetView(String budgetId, BigDecimal total, String paymentStatus) {
        static BudgetView from(ServiceOrder order) {
            return new BudgetView(order.getBudgetId(), order.getBudgetTotal(), order.getPaymentStatus());
        }
    }

    public record HistoryView(Long id, ServiceOrderStatus status, String comment, LocalDateTime changedAt) {
        static HistoryView from(ServiceOrderStatusHistory history) {
            return new HistoryView(history.getId(), history.getStatus(), history.getComment(), history.getChangedAt());
        }
    }
}
