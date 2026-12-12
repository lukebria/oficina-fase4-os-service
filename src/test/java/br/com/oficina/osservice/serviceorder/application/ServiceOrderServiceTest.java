package br.com.oficina.osservice.serviceorder.application;

import br.com.oficina.osservice.customer.application.port.out.CustomerRepositoryPort;
import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.messaging.application.port.out.DomainEventPublisher;
import br.com.oficina.osservice.messaging.domain.contract.OrdemServicoStatusAlterado;
import br.com.oficina.osservice.saga.application.port.in.StartSagaUseCase;
import br.com.oficina.osservice.serviceorder.ServiceOrderFixtures;
import br.com.oficina.osservice.serviceorder.application.port.in.CreateServiceOrderCommand;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderNotificationPort;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.exception.BusinessException;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import br.com.oficina.osservice.vehicle.application.port.out.VehicleRepositoryPort;
import br.com.oficina.osservice.vehicle.domain.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceOrderServiceTest {

    private static final String VALID_CPF = "52998224725";

    @Mock
    ServiceOrderRepositoryPort serviceOrders;
    @Mock
    CustomerRepositoryPort customers;
    @Mock
    VehicleRepositoryPort vehicles;
    @Mock
    ServiceOrderNotificationPort notifications;
    @Mock
    BusinessMetrics metrics;
    @Mock
    DomainEventPublisher events;
    @Mock
    StartSagaUseCase sagas;

    ServiceOrderService service;

    private Customer customer;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        var statusChanger = new ServiceOrderStatusChanger(serviceOrders, notifications, metrics, events,
                java.time.Clock.systemUTC());
        service = new ServiceOrderService(serviceOrders, customers, vehicles, statusChanger, metrics, sagas);
        customer = new Customer("João Silva", VALID_CPF, "joao@email.com", "11999999999");
        vehicle = new Vehicle(customer, "ABC1234", "Fiat", "Uno", 2020);
    }

    private CreateServiceOrderCommand command(String document, String plate) {
        return new CreateServiceOrderCommand(
                document,
                new CreateServiceOrderCommand.CustomerData("João Silva", "joao@email.com", "11999999999"),
                new CreateServiceOrderCommand.VehicleData(plate, "Fiat", "Uno", 2020),
                "Barulho no motor"
        );
    }

    @Test
    void createShouldOpenOrderAsReceivedReusingExistingCustomerAndVehicle() {
        when(customers.findByDocument(VALID_CPF)).thenReturn(Optional.of(customer));
        when(vehicles.findByPlate("ABC1234")).thenReturn(Optional.of(vehicle));
        when(serviceOrders.existsByCode(anyString())).thenReturn(false);
        when(serviceOrders.save(any(ServiceOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        var created = service.create(command("529.982.247-25", "ABC-1234"));

        assertThat(created.getStatus()).isEqualTo(ServiceOrderStatus.RECEBIDA);
        assertThat(created.getCode()).startsWith("OS-");
        assertThat(created.getCustomer()).isSameAs(customer);
        assertThat(created.getVehicle()).isSameAs(vehicle);
        verify(metrics).recordServiceOrderCreated();
        verify(notifications).notifyStatusChanged(created);
        verify(sagas).start(created);

        var event = ArgumentCaptor.forClass(OrdemServicoStatusAlterado.class);
        verify(events).publish(eq("os-" + created.getId()), event.capture());
        assertThat(event.getValue().previousStatus()).isNull();
        assertThat(event.getValue().newStatus()).isEqualTo("RECEBIDA");
        assertThat(event.getValue().osCode()).isEqualTo(created.getCode());
        assertThat(event.getValue().changedAt()).isNotNull();
    }

    @Test
    void createShouldRegisterNewCustomerAndVehicleWhenMissing() {
        when(customers.findByDocument(VALID_CPF)).thenReturn(Optional.empty());
        when(customers.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(vehicles.findByPlate("ABC1234")).thenReturn(Optional.empty());
        when(vehicles.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));
        when(serviceOrders.existsByCode(anyString())).thenReturn(false);
        when(serviceOrders.save(any(ServiceOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        var created = service.create(command(VALID_CPF, "ABC1234"));

        assertThat(created.getCustomer().getDocument()).isEqualTo(VALID_CPF);
        assertThat(created.getVehicle().getPlate()).isEqualTo("ABC1234");
    }

    @Test
    void createShouldRejectInvalidDocument() {
        assertThatThrownBy(() -> service.create(command("11111111111", "ABC1234")))
                .isInstanceOf(BusinessException.class);
        verify(serviceOrders, never()).save(any());
    }

    @Test
    void createShouldFailWhenNoUniqueCodeCanBeGenerated() {
        when(customers.findByDocument(VALID_CPF)).thenReturn(Optional.of(customer));
        when(vehicles.findByPlate("ABC1234")).thenReturn(Optional.of(vehicle));
        when(serviceOrders.existsByCode(anyString())).thenReturn(true);

        assertThatThrownBy(() -> service.create(command(VALID_CPF, "ABC1234")))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void listShouldUseActiveOrderingByDefaultAndFullListWhenAll() {
        var order = new ServiceOrder("OS-1", customer, vehicle, null);
        when(serviceOrders.findActiveOrderedByStatusPriority()).thenReturn(List.of(order));
        when(serviceOrders.findAll()).thenReturn(List.of(order, order));

        assertThat(service.list(false)).hasSize(1);
        assertThat(service.list(true)).hasSize(2);
    }

    @Test
    void findByIdShouldReturn404WhenMissing() {
        when(serviceOrders.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void deliverShouldMoveFinalizedOrderToDeliveredAndRecordDuration() {
        var order = ServiceOrderFixtures.advanceTo(new ServiceOrder("OS-2", customer, vehicle, null), ServiceOrderStatus.FINALIZADA);
        when(serviceOrders.findById(2L)).thenReturn(Optional.of(order));
        when(serviceOrders.save(order)).thenReturn(order);

        var delivered = service.deliver(2L);

        assertThat(delivered.getStatus()).isEqualTo(ServiceOrderStatus.ENTREGUE);
        verify(serviceOrders).save(order);
        verify(metrics).recordServiceOrderStatusDuration(eq(ServiceOrderStatus.FINALIZADA), any(Duration.class));
        verify(notifications).notifyStatusChanged(order);

        var event = ArgumentCaptor.forClass(OrdemServicoStatusAlterado.class);
        verify(events).publish(anyString(), event.capture());
        assertThat(event.getValue().previousStatus()).isEqualTo("FINALIZADA");
        assertThat(event.getValue().newStatus()).isEqualTo("ENTREGUE");
    }

    @Test
    void deliverShouldRejectOrderThatIsNotFinalized() {
        var order = new ServiceOrder("OS-3", customer, vehicle, null);
        when(serviceOrders.findById(3L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.deliver(3L)).isInstanceOf(BusinessException.class);
        verify(serviceOrders, never()).save(any());
        verify(events, never()).publish(anyString(), any());
    }

    @Test
    void findByCodeShouldReturnOrderOnlyForItsOwnCustomer() {
        var order = new ServiceOrder("OS-4", customer, vehicle, null);
        when(serviceOrders.findByCode("OS-4")).thenReturn(Optional.of(order));

        assertThat(service.findByCode("OS-4", "529.982.247-25")).isSameAs(order);
        assertThatThrownBy(() -> service.findByCode("OS-4", "11144477735"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void findByCodeShouldReturn404WhenCodeDoesNotExist() {
        when(serviceOrders.findByCode("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByCode("NOPE", VALID_CPF)).isInstanceOf(BusinessException.class);
    }
}
