package br.com.oficina.osservice.messaging;

import br.com.oficina.osservice.messaging.application.MessagingHousekeeping;
import br.com.oficina.osservice.messaging.application.OutboxWriter;
import br.com.oficina.osservice.messaging.application.ReplyDispatcher;
import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.serviceorder.application.port.in.CreateServiceOrderCommand;
import br.com.oficina.osservice.serviceorder.application.port.in.ServiceOrderUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mensageria com Spring + H2 reais e {@code app.messaging.enabled=false} (padrão): o outbox grava na transação de
 * negócio, a seleção do relay respeita a ordem FIFO por grupo e o consumo é idempotente, sem nenhum bean AWS.
 */
@SpringBootTest
@ActiveProfiles("test")
class MessagingIntegrationTest {
    private static final String REPLY = """
            {"messageId":"%s","type":"ReservaLiberada","version":1,"sagaId":"%s","correlationId":"c",
             "occurredAt":"2026-12-12T12:00:00Z","source":"oficina-fase4-execution-service","payload":{"osId":1}}
            """;

    @Autowired
    ApplicationContext context;
    @Autowired
    OutboxWriter writer;
    @Autowired
    OutboxRepositoryPort outbox;
    @Autowired
    ReplyDispatcher dispatcher;
    @Autowired
    MessagingHousekeeping housekeeping;
    @Autowired
    ServiceOrderUseCase serviceOrders;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void cleanTables() {
        jdbc.update("DELETE FROM outbox");
        jdbc.update("DELETE FROM processed_message");
    }

    private int outboxRows(String type) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM outbox WHERE message_type = ?", Integer.class, type);
    }

    private OutboxMessage pending(String group, Instant now) {
        return outbox.save(OutboxMessage.pending(UUID.randomUUID(), Destination.EXECUTION_COMMANDS,
                "ExecutarServico", UUID.randomUUID(), group, "c", null, "{}", now));
    }

    @Test
    void messagingDisabledShouldNotCreateAwsBeans() {
        assertThat(context.getBeanNamesForType(SqsClient.class)).isEmpty();
    }

    @Test
    void writerShouldRequireAnOpenTransaction() {
        var command = new ExecutarServico(1L, "b");
        var sagaId = UUID.randomUUID();
        assertThatThrownBy(() -> writer.send(sagaId, "c", command))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void rolledBackTransactionShouldLeaveNoOutboxRow() {
        tx.executeWithoutResult(status -> {
            writer.send(UUID.randomUUID(), "c", new ExecutarServico(1L, "b"));
            status.setRollbackOnly();
        });

        assertThat(outboxRows("ExecutarServico")).isZero();
    }

    @Test
    void openingServiceOrderShouldWriteStatusChangedEvent() {
        var order = serviceOrders.create(new CreateServiceOrderCommand(
                "52998224725",
                new CreateServiceOrderCommand.CustomerData("João Silva", "joao@email.com", "11999999999"),
                new CreateServiceOrderCommand.VehicleData("MSG" + (1000 + (int) (System.nanoTime() % 9000)),
                        "Fiat", "Uno", 2020),
                "Teste de mensageria"));

        var group = jdbc.queryForObject(
                "SELECT message_group_id FROM outbox WHERE message_type = 'OrdemServicoStatusAlterado'", String.class);
        assertThat(group).isEqualTo("os-" + order.getId());
        var destination = jdbc.queryForObject(
                "SELECT destination FROM outbox WHERE message_type = 'OrdemServicoStatusAlterado'", String.class);
        assertThat(destination).isEqualTo("OS_EVENTS");
    }

    @Test
    void relaySelectionShouldReturnOnlyTheOldestPendingMessagePerGroup() {
        var now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        var a1 = pending("grupo-a", now);
        var a2 = pending("grupo-a", now);
        var b1 = pending("grupo-b", now);
        var future = OutboxMessage.pending(UUID.randomUUID(), Destination.BILLING_COMMANDS, "GerarOrcamento",
                UUID.randomUUID(), "grupo-c", "c", null, "{}", now);
        future.registerFailure("falha", now, 10);
        outbox.save(future);

        var firstBatch = tx.execute(status -> outbox.lockNextBatch(now.plusSeconds(1), 10));
        assertThat(firstBatch).extracting(OutboxMessage::getMessageId)
                .containsExactly(a1.getMessageId(), b1.getMessageId());

        tx.executeWithoutResult(status -> {
            var locked = outbox.lockNextBatch(now.plusSeconds(1), 10);
            locked.forEach(message -> {
                message.markSent(now);
                outbox.save(message);
            });
        });

        var secondBatch = tx.execute(status -> outbox.lockNextBatch(now.plusSeconds(1), 10));
        assertThat(secondBatch).extracting(OutboxMessage::getMessageId).containsExactly(a2.getMessageId());

        var afterBackoff = tx.execute(status -> outbox.lockNextBatch(now.plusSeconds(3), 10));
        assertThat(afterBackoff).extracting(OutboxMessage::getMessageId)
                .containsExactly(a2.getMessageId(), future.getMessageId());
    }

    @Test
    void dispatcherShouldProcessEachReplyOnlyOnce() {
        var body = REPLY.formatted(UUID.randomUUID(), UUID.randomUUID());

        assertThat(dispatcher.dispatch(body).outcome()).isEqualTo(ReplyDispatcher.Outcome.PROCESSED);
        assertThat(dispatcher.dispatch(body).outcome()).isEqualTo(ReplyDispatcher.Outcome.DUPLICATE);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM processed_message", Integer.class)).isEqualTo(1);
    }

    @Test
    void housekeepingShouldDeleteOnlyOldRows() {
        var now = Instant.now();
        var old = pending("grupo-velho", now);
        var recent = pending("grupo-novo", now);
        jdbc.update("UPDATE outbox SET status = 'SENT', sent_at = ? WHERE message_id = ?",
                Timestamp.from(now.minus(30, ChronoUnit.DAYS)), old.getMessageId());
        jdbc.update("UPDATE outbox SET status = 'SENT', sent_at = ? WHERE message_id = ?",
                Timestamp.from(now), recent.getMessageId());
        dispatcher.dispatch(REPLY.formatted(UUID.randomUUID(), UUID.randomUUID()));
        jdbc.update("UPDATE processed_message SET processed_at = ?", Timestamp.from(now.minus(30, ChronoUnit.DAYS)));

        housekeeping.purge();

        assertThat(jdbc.queryForList("SELECT message_group_id FROM outbox", String.class)).containsExactly("grupo-novo");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM processed_message", Integer.class)).isZero();
    }
}
