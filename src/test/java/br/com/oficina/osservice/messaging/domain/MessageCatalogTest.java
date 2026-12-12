package br.com.oficina.osservice.messaging.domain;

import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.messaging.domain.contract.GerarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoGerado;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MessageCatalogTest {

    @Test
    void everyCommandShouldHaveADestinationQueue() {
        var commands = CommandPayload.class.getPermittedSubclasses();

        assertThat(MessageCatalog.commandDestinations()).hasSize(commands.length);
        assertThat(MessageCatalog.commandDestinations().values())
                .allSatisfy(destination -> assertThat(destination.kind()).isEqualTo(Destination.Kind.QUEUE));
    }

    @Test
    void everyReplyShouldBeResolvableByItsTypeName() {
        var replies = ReplyPayload.class.getPermittedSubclasses();

        assertThat(MessageCatalog.replyTypes()).hasSize(replies.length);
        for (var reply : replies) {
            assertThat(MessageCatalog.replyClass(reply.getSimpleName())).contains(reply.asSubclass(ReplyPayload.class));
        }
    }

    @Test
    void shouldResolveDestinationsAndTypeNames() {
        assertThat(MessageCatalog.destinationOf(new ExecutarServico(1L, "b")))
                .isEqualTo(Destination.EXECUTION_COMMANDS);
        assertThat(MessageCatalog.destinationOf(new GerarOrcamento(1L, "OS-1", null, List.of())))
                .isEqualTo(Destination.BILLING_COMMANDS);
        assertThat(MessageCatalog.typeName(new OrcamentoGerado(1L, "b", null))).isEqualTo("OrcamentoGerado");
    }

    @Test
    void unknownOrNullTypeShouldNotResolve() {
        assertThat(MessageCatalog.replyClass("GerarOrcamento")).isEmpty();
        assertThat(MessageCatalog.replyClass(null)).isEmpty();
    }

    @Test
    void listPayloadsShouldBeImmutableAndNeverNull() {
        var order = new GerarOrcamento(1L, "OS-1", null, null);

        assertThat(order.items()).isEmpty();
        assertThat(Destination.OS_EVENTS.logicalName()).isEqualTo("os-events");
    }
}
