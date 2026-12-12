package br.com.oficina.osservice.serviceorder.application;

import br.com.oficina.osservice.customer.application.port.out.CustomerRepositoryPort;
import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.messaging.application.port.out.DomainEventPublisher;
import br.com.oficina.osservice.messaging.domain.contract.OrdemServicoStatusAlterado;
import br.com.oficina.osservice.serviceorder.application.port.in.CreateServiceOrderCommand;
import br.com.oficina.osservice.serviceorder.application.port.in.PublicServiceOrderUseCase;
import br.com.oficina.osservice.serviceorder.application.port.in.ServiceOrderUseCase;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderNotificationPort;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.exception.BusinessException;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import br.com.oficina.osservice.shared.validation.DocumentValidator;
import br.com.oficina.osservice.shared.validation.PlateValidator;
import br.com.oficina.osservice.vehicle.application.port.out.VehicleRepositoryPort;
import br.com.oficina.osservice.vehicle.domain.Vehicle;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class ServiceOrderService implements ServiceOrderUseCase, PublicServiceOrderUseCase {
    private static final int MAX_CODE_GENERATION_ATTEMPTS = 5;
    private static final int MIN_HISTORY_ENTRIES_FOR_DURATION = 2;
    private static final String NOT_FOUND_FOR_DATA = "Ordem de serviço não encontrada para os dados informados.";

    private final ServiceOrderRepositoryPort serviceOrders;
    private final CustomerRepositoryPort customers;
    private final VehicleRepositoryPort vehicles;
    private final ServiceOrderNotificationPort notifications;
    private final BusinessMetrics metrics;
    private final DomainEventPublisher events;

    public ServiceOrderService(
            ServiceOrderRepositoryPort serviceOrders,
            CustomerRepositoryPort customers,
            VehicleRepositoryPort vehicles,
            ServiceOrderNotificationPort notifications,
            BusinessMetrics metrics,
            DomainEventPublisher events
    ) {
        this.serviceOrders = serviceOrders;
        this.customers = customers;
        this.vehicles = vehicles;
        this.notifications = notifications;
        this.metrics = metrics;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceOrder> list(boolean all) {
        return all ? serviceOrders.findAll() : serviceOrders.findActiveOrderedByStatusPriority();
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceOrder findById(Long id) {
        return findEntity(id);
    }

    /**
     * Abre a OS em RECEBIDA. A partir daqui o fluxo (diagnóstico → orçamento → aprovação → pagamento → execução) é
     * conduzido pelo orquestrador da saga (plano 07), que é disparado pela abertura.
     */
    @Override
    @Transactional
    public ServiceOrder create(CreateServiceOrderCommand command) {
        var document = DocumentValidator.requireValid(command.customerDocument());
        var plate = PlateValidator.requireValid(command.vehicle().plate());

        var customer = resolveCustomer(command.customer(), document);
        var vehicle = resolveVehicle(command.vehicle(), customer, plate);

        var order = new ServiceOrder(generateUniqueOrderCode(), customer, vehicle, command.customerNotes());
        var saved = serviceOrders.save(order);
        metrics.recordServiceOrderCreated();
        publishStatusChanged(saved, null);
        notifications.notifyStatusChanged(saved);
        return saved;
    }

    @Override
    @Transactional
    public ServiceOrder deliver(Long id) {
        var order = findEntity(id);
        var previousStatus = order.getStatus();
        order.deliver();
        serviceOrders.save(order);
        recordPreviousStatusDuration(order);
        publishStatusChanged(order, previousStatus);
        notifications.notifyStatusChanged(order);
        return order;
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceOrder findByCode(String code, String document) {
        var normalizedDocument = DocumentValidator.normalize(document);
        var order = serviceOrders.findByCode(code)
                .orElseThrow(() -> new BusinessException(NOT_FOUND_FOR_DATA, HttpStatus.NOT_FOUND));
        if (!order.getCustomer().getDocument().equals(normalizedDocument)) {
            throw new BusinessException(NOT_FOUND_FOR_DATA, HttpStatus.NOT_FOUND);
        }
        return order;
    }

    /**
     * Evento de domínio no tópico SNS da OS, gravado no outbox desta mesma transação (plano 04.3). Grupo FIFO por OS,
     * para os eventos de uma mesma OS chegarem em ordem.
     */
    private void publishStatusChanged(ServiceOrder order, ServiceOrderStatus previousStatus) {
        events.publish("os-" + order.getId(), new OrdemServicoStatusAlterado(
                order.getId(),
                order.getCode(),
                previousStatus == null ? null : previousStatus.name(),
                order.getStatus().name(),
                order.getStatusReason(),
                Instant.now()));
    }

    private Customer resolveCustomer(CreateServiceOrderCommand.CustomerData data, String document) {
        var customer = customers.findByDocument(document)
                .orElseGet(() -> customers.save(new Customer(data.name(), document, data.email(), data.phone())));
        customer.update(data.name(), document, data.email(), data.phone(), null);
        customers.save(customer);
        return customer;
    }

    private Vehicle resolveVehicle(CreateServiceOrderCommand.VehicleData data, Customer customer, String plate) {
        var vehicle = vehicles.findByPlate(plate)
                .orElseGet(() -> vehicles.save(new Vehicle(customer, plate, data.brand(), data.model(), data.manufacturingYear())));
        vehicle.update(customer, plate, data.brand(), data.model(), data.manufacturingYear());
        vehicles.save(vehicle);
        return vehicle;
    }

    /**
     * Métrica de observabilidade (dashboard "tempo médio de execução por status"): quanto tempo a OS ficou no status
     * anterior, comparando as duas últimas entradas do histórico. Não falha a operação se o histórico for curto.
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

    private ServiceOrder findEntity(Long id) {
        return serviceOrders.findById(id)
                .orElseThrow(() -> new BusinessException("Ordem de serviço não encontrada.", HttpStatus.NOT_FOUND));
    }

    // Checa unicidade antes do insert em vez de reagir a um conflito: no Postgres, uma violação de constraint aborta
    // a transação inteira, então um save() seguinte na mesma transação falharia de qualquer forma.
    private String generateUniqueOrderCode() {
        for (int attempt = 1; attempt <= MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            var code = generateOrderCode();
            if (!serviceOrders.existsByCode(code)) {
                return code;
            }
        }
        throw new BusinessException("Não foi possível gerar um código único para a OS. Tente novamente.", HttpStatus.CONFLICT);
    }

    private String generateOrderCode() {
        var date = DateTimeFormatter.BASIC_ISO_DATE.format(OffsetDateTime.now());
        var random = String.format("%05d", ThreadLocalRandom.current().nextInt(0, 100000));
        return "OS-" + date + "-" + random;
    }
}
