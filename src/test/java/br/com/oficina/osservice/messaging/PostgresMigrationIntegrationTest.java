package br.com.oficina.osservice.messaging;

import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Roda as migrações reais (V1, V2...) num PostgreSQL de verdade e sobe o contexto com {@code ddl-auto=validate}, como
 * em produção. Os demais testes usam H2 com {@code create-drop} e não executam o Flyway (o H2 nem aceita
 * {@code TIMESTAMPTZ}), então sem este teste um erro de SQL ou uma divergência entre migração e entidade JPA só
 * apareceria no deploy. Também valida a query do relay ({@code FOR UPDATE SKIP LOCKED}) no dialeto real.
 * Pulado quando não há Docker disponível (o runner do CI tem).
 */
@SpringBootTest(properties = {
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    Flyway flyway;
    @Autowired
    OutboxRepositoryPort outbox;
    @Autowired
    TransactionTemplate tx;

    @Test
    void allMigrationsShouldApplyAndMatchTheEntities() {
        assertThat(flyway.info().applied()).extracting(info -> info.getVersion().getVersion())
                .containsExactly("1", "2", "3");
    }

    @Test
    void relaySelectionShouldWorkOnPostgres() {
        var now = Instant.now();
        var first = outbox.save(OutboxMessage.pending(UUID.randomUUID(), Destination.BILLING_COMMANDS,
                "GerarOrcamento", UUID.randomUUID(), "pg-grupo", "c", null, "{}", now));
        outbox.save(OutboxMessage.pending(UUID.randomUUID(), Destination.BILLING_COMMANDS,
                "CancelarOrcamento", UUID.randomUUID(), "pg-grupo", "c", null, "{}", now));

        var batch = tx.execute(status -> outbox.lockNextBatch(now.plusSeconds(1), 10));

        assertThat(batch).extracting(OutboxMessage::getMessageId).containsExactly(first.getMessageId());
    }
}
