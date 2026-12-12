package br.com.oficina.osservice.saga.bdd;

import br.com.oficina.osservice.auth.application.port.out.UserRepositoryPort;
import br.com.oficina.osservice.auth.domain.User;
import br.com.oficina.osservice.messaging.application.ReplyDispatcher;
import br.com.oficina.osservice.saga.application.SagaTimeoutHandler;
import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.shared.domain.Role;
import br.com.oficina.osservice.shared.security.JwtService;
import io.cucumber.java.Before;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Passos dos cenários da saga. O atendente usa a API REST de verdade (com JWT); Billing e Execution são simulados
 * entregando ao {@link ReplyDispatcher} os exemplos de {@code docs/contracts/replies/} (o mesmo caminho de uma
 * mensagem lida da fila SQS). Os comandos enviados são conferidos no outbox.
 */
public class SagaSteps {
    private static final Path REPLIES = Path.of("docs", "contracts", "replies");
    private static final AtomicInteger PLATE_SEQUENCE = new AtomicInteger(ThreadLocalRandom.current().nextInt(1000, 5000));

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepositoryPort users;
    @Autowired
    JwtService jwtService;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    ReplyDispatcher dispatcher;
    @Autowired
    SagaTimeoutHandler timeouts;
    @Autowired
    SagaRepositoryPort sagas;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JsonMapper json;

    private String token;
    private Long osId;
    private UUID sagaId;
    private String lastReply;
    private int commandsBeforeLastAction;

    @Before
    public void createAttendant() {
        var attendant = users.save(new User("Atendente BDD", "bdd-" + UUID.randomUUID() + "@teste.com",
                passwordEncoder.encode("Senha@123"), Role.ATTENDANT));
        token = "Bearer " + jwtService.generate(attendant);
    }

    @Dado("que um atendente abriu uma OS")
    public void openServiceOrder() throws Exception {
        var plate = "BDD" + PLATE_SEQUENCE.incrementAndGet() % 10000;
        var body = """
                {"customerDocument":"52998224725",
                 "customer":{"name":"Cliente BDD","email":"cliente.bdd@teste.com","phone":"11999990000"},
                 "vehicle":{"plate":"%s","brand":"Fiat","model":"Uno","manufacturingYear":2020},
                 "customerNotes":"Barulho ao frear"}
                """.formatted(plate);
        var response = mvc.perform(post("/api/service-orders").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        osId = json.readTree(response).get("id").asLong();
        sagaId = sagas.findByServiceOrderId(osId).orElseThrow().getId();
    }

    @Quando("o {word} responde {string}")
    public void serviceReplies(String service, String type) throws IOException {
        reply(type, null);
    }

    @Quando("o {word} responde {string} com motivo {string}")
    public void serviceRepliesWithReason(String service, String type, String reason) throws IOException {
        reply(type, reason);
    }

    @Quando("a mesma resposta chega de novo")
    public void sameReplyAgain() {
        commandsBeforeLastAction = commands().size();
        assertThat(dispatcher.dispatch(lastReply).outcome()).isEqualTo(ReplyDispatcher.Outcome.DUPLICATE);
    }

    @Quando("o prazo do passo atual vence")
    public void currentDeadlineExpires() {
        commandsBeforeLastAction = commands().size();
        var deadline = sagas.findById(sagaId).orElseThrow().getDeadlineAt();
        assertThat(deadline).as("o passo atual deveria ter prazo").isNotNull();
        clock.moveTo(deadline.plusSeconds(1));
        timeouts.handleOverdue();
    }

    @Quando("o prazo da compensação vence {int} vez(es)")
    public void compensationDeadlineExpires(int times) {
        for (var i = 0; i < times; i++) {
            currentDeadlineExpires();
        }
    }

    @Quando("o atendente registra a entrega")
    public void attendantDelivers() throws Exception {
        mvc.perform(post("/api/service-orders/{id}/delivery", osId).header("Authorization", token))
                .andExpect(status().isOk());
    }

    @Entao("a OS está {string}")
    public void orderStatusIs(String expected) throws Exception {
        assertThat(saga().get("osStatus").asString()).isEqualTo(expected);
    }

    @Entao("a saga está {string}")
    public void sagaStateIs(String expected) throws Exception {
        assertThat(saga().get("state").asString()).isEqualTo(expected);
    }

    @Entao("a saga está {string} no passo {string}")
    public void sagaStateAndStepAre(String state, String step) throws Exception {
        var saga = saga();
        assertThat(saga.get("state").asString()).isEqualTo(state);
        assertThat(saga.get("currentStep").asString()).isEqualTo(step);
    }

    @Entao("o comando {string} foi enviado")
    public void commandWasSent(String type) {
        assertThat(commands()).contains(type);
    }

    @Entao("o comando {string} foi enviado {int} vez(es)")
    public void commandWasSentTimes(String type, int times) {
        assertThat(commands().stream().filter(type::equals).count()).isEqualTo(times);
    }

    @Entao("os últimos comandos enviados foram {string}")
    public void lastCommandsWere(String expected) {
        var types = Arrays.stream(expected.split(",")).map(String::trim).toList();
        var all = commands();
        assertThat(all.subList(all.size() - types.size(), all.size())).isEqualTo(types);
    }

    @Entao("nenhum comando novo foi enviado")
    public void noNewCommand() {
        assertThat(commands()).hasSize(commandsBeforeLastAction);
    }

    @Entao("a linha do tempo registra a resposta {string} como ignorada")
    public void timelineHasIgnoredReply(String type) throws Exception {
        var ignored = new ArrayList<String>();
        saga().get("history").forEach(entry -> {
            if ("REPLY_IGNORED".equals(entry.get("kind").asString())) {
                ignored.add(entry.get("messageType").asString());
            }
        });
        assertThat(ignored).contains(type);
    }

    @Entao("a linha do tempo registra um prazo vencido")
    public void timelineHasTimeout() throws Exception {
        var kinds = new ArrayList<String>();
        saga().get("history").forEach(entry -> kinds.add(entry.get("kind").asString()));
        assertThat(kinds).contains("TIMEOUT");
    }

    private void reply(String type, String reason) throws IOException {
        commandsBeforeLastAction = commands().size();
        var envelope = (ObjectNode) json.readTree(Files.readString(REPLIES.resolve(type + ".json")));
        envelope.put("messageId", UUID.randomUUID().toString());
        envelope.put("sagaId", sagaId.toString());
        var payload = (ObjectNode) envelope.get("payload");
        payload.put("osId", osId);
        if (reason != null) {
            payload.put("reason", reason);
        }
        lastReply = json.writeValueAsString(envelope);
        dispatcher.dispatch(lastReply);
    }

    private JsonNode saga() throws Exception {
        var response = mvc.perform(get("/api/sagas/{osId}", osId).header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    /** Comandos da saga gravados no outbox, na ordem de envio. */
    private List<String> commands() {
        return Collections.unmodifiableList(jdbc.queryForList(
                "SELECT message_type FROM outbox WHERE saga_id = ? ORDER BY id", String.class, sagaId));
    }
}
