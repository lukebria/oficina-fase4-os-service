package br.com.oficina.osservice.shared.api;

import br.com.oficina.osservice.auth.application.port.out.UserRepositoryPort;
import br.com.oficina.osservice.auth.domain.User;
import br.com.oficina.osservice.customer.application.port.out.CustomerRepositoryPort;
import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.serviceorder.ServiceOrderFixtures;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.config.JwtProperties;
import br.com.oficina.osservice.shared.domain.Role;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.security.JwtService;
import br.com.oficina.osservice.shared.security.TestCustomerTokens;
import br.com.oficina.osservice.vehicle.application.port.out.VehicleRepositoryPort;
import br.com.oficina.osservice.vehicle.domain.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testes de ponta a ponta com Spring/H2 reais (sem mocks). Ao contrário dos testes unitários de application service,
 * que mockam as portas de saída, estes exercitam o Hibernate de verdade com {@code open-in-view: false}, então
 * pegam regressões de LazyInitializationException quando um DTO passa a acessar uma associação LAZY fora da
 * transação — exatamente a classe de bug encontrada em VehicleResponseDto/ServiceOrderResponseDto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LazyAssociationSerializationIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepositoryPort users;
    @Autowired
    CustomerRepositoryPort customers;
    @Autowired
    VehicleRepositoryPort vehicles;
    @Autowired
    ServiceOrderRepositoryPort serviceOrders;
    @Autowired
    JwtService jwtService;
    @Autowired
    JwtProperties jwtProperties;
    @Autowired
    PasswordEncoder passwordEncoder;

    private String token;

    @BeforeEach
    void setUp() {
        var admin = users.save(new User("Admin", "admin-" + System.nanoTime() + "@teste.com",
                passwordEncoder.encode("Admin@123"), Role.ADMIN));
        token = jwtService.generate(admin);
    }

    @Test
    void shouldSerializeVehicleListAndDetailWithoutLazyInitializationException() throws Exception {
        var nanos = String.valueOf(System.nanoTime());
        var customer = customers.save(new Customer("João Silva", uniqueDocument(nanos), "joao-" + nanos + "@teste.com", "11999999999"));
        var plate = "V" + nanos.substring(nanos.length() - 6);
        var vehicle = vehicles.save(new Vehicle(customer, plate, "Fiat", "Uno", 2020));

        // A lista mistura dados de tod méthodo de teste desta classe (mesmo H2, ordem de execução não garantida);
        // o ponto aqui é só confirmar que a serialização não estoura LazyInitializationException.
        mvc.perform(get("/api/vehicles").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mvc.perform(get("/api/vehicles/" + vehicle.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("João Silva"));
    }

    @Test
    void shouldSerializeServiceOrderListAndDetailWithoutLazyInitializationException() throws Exception {
        var nanos = String.valueOf(System.nanoTime());
        var document = uniqueDocument(nanos);
        var plate = "X" + nanos.substring(nanos.length() - 6);
        var orderCode = "OS-LAZY-" + nanos;
        var customer = customers.save(new Customer("Maria Souza", document, "maria-" + nanos + "@teste.com", "11988888888"));
        var vehicle = vehicles.save(new Vehicle(customer, plate, "Toyota", "Corolla", 2022));

        var order = ServiceOrderFixtures.advanceTo(new ServiceOrder(orderCode, customer, vehicle, "Barulho no motor"),
                ServiceOrderStatus.AGUARDANDO_APROVACAO);
        var saved = serviceOrders.save(order);

        // Mesma ressalva: a lista mistura dados de outros métodos de teste; só a chamada por id abaixo é
        // determinística o suficiente para asserções de conteúdo.
        mvc.perform(get("/api/service-orders").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mvc.perform(get("/api/service-orders/" + saved.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.name").value("Maria Souza"))
                .andExpect(jsonPath("$.vehicle.plate").value(plate))
                .andExpect(jsonPath("$.status").value("AGUARDANDO_APROVACAO"))
                .andExpect(jsonPath("$.budget.budgetId").value(ServiceOrderFixtures.BUDGET_ID))
                .andExpect(jsonPath("$.budget.total").value(330.00))
                .andExpect(jsonPath("$.history.length()").value(3));

        var customerToken = TestCustomerTokens.forDocument(document, jwtProperties.customerSecret());
        mvc.perform(get("/api/public/service-orders/" + orderCode).header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Maria Souza"))
                .andExpect(jsonPath("$.diagnosis").value("Troca de óleo e filtro"))
                .andExpect(jsonPath("$.budget.total").value(330.00));
    }

    /** H2 em memória é compartilhado entre testes de integração; evita colisão em UNIQUE(document). */
    private static String uniqueDocument(String nanos) {
        return nanos.substring(nanos.length() - 11);
    }
}
