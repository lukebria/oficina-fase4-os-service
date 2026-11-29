package br.com.oficina.osservice.serviceorder.adapter.out.persistence;

import br.com.oficina.osservice.customer.adapter.out.persistence.CustomerJpaEntity;
import br.com.oficina.osservice.customer.adapter.out.persistence.CustomerMapper;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrderStatusHistory;
import br.com.oficina.osservice.vehicle.adapter.out.persistence.VehicleJpaEntity;
import br.com.oficina.osservice.vehicle.adapter.out.persistence.VehicleMapper;
import jakarta.persistence.EntityManager;

final class ServiceOrderMapper {
    private ServiceOrderMapper() {}

    static ServiceOrder toDomain(ServiceOrderJpaEntity entity) {
        var order = new ServiceOrder(
                entity.getId(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getCode(),
                CustomerMapper.toDomain(entity.getCustomer()),
                VehicleMapper.toDomain(entity.getVehicle()),
                entity.getStatus(),
                entity.getCustomerNotes(),
                new ServiceOrder.Snapshot(
                        entity.getDiagnosis(),
                        entity.getBudgetId(),
                        entity.getBudgetTotal(),
                        entity.getPaymentStatus(),
                        entity.getStatusReason(),
                        entity.getApprovedAt(),
                        entity.getStartedAt(),
                        entity.getFinalizedAt(),
                        entity.getDeliveredAt(),
                        entity.getCancelledAt()
                )
        );

        entity.getHistory().forEach(item -> order.getHistory().add(new ServiceOrderStatusHistory(
                item.getId(),
                order,
                item.getStatus(),
                item.getComment(),
                item.getChangedAt()
        )));

        return order;
    }

    static ServiceOrderJpaEntity toNewEntity(ServiceOrder domain, EntityManager entityManager) {
        var customerRef = entityManager.getReference(CustomerJpaEntity.class, domain.getCustomer().getId());
        var vehicleRef = entityManager.getReference(VehicleJpaEntity.class, domain.getVehicle().getId());

        var entity = new ServiceOrderJpaEntity(domain.getCode(), customerRef, vehicleRef, domain.getCustomerNotes());
        applyScalars(domain, entity);

        for (ServiceOrderStatusHistory item : domain.getHistory()) {
            entity.getHistory().add(new ServiceOrderStatusHistoryJpaEntity(entity, item.getStatus(), item.getComment(), item.getChangedAt()));
        }

        return entity;
    }

    // O histórico só cresce (nunca remove): update sincroniza os campos escalares e anexa as entradas novas.
    static void applyToEntity(ServiceOrder domain, ServiceOrderJpaEntity entity) {
        applyScalars(domain, entity);

        var newHistoryEntries = domain.getHistory().subList(entity.getHistory().size(), domain.getHistory().size());
        for (ServiceOrderStatusHistory item : newHistoryEntries) {
            entity.getHistory().add(new ServiceOrderStatusHistoryJpaEntity(entity, item.getStatus(), item.getComment(), item.getChangedAt()));
        }
    }

    private static void applyScalars(ServiceOrder domain, ServiceOrderJpaEntity entity) {
        entity.setStatus(domain.getStatus());
        entity.setDiagnosis(domain.getDiagnosis());
        entity.setBudgetId(domain.getBudgetId());
        entity.setBudgetTotal(domain.getBudgetTotal());
        entity.setPaymentStatus(domain.getPaymentStatus());
        entity.setStatusReason(domain.getStatusReason());
        entity.setApprovedAt(domain.getApprovedAt());
        entity.setStartedAt(domain.getStartedAt());
        entity.setFinalizedAt(domain.getFinalizedAt());
        entity.setDeliveredAt(domain.getDeliveredAt());
        entity.setCancelledAt(domain.getCancelledAt());
    }
}
