package br.com.oficina.osservice.messaging;

import br.com.oficina.osservice.messaging.domain.MessageCatalog;
import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.EventPayload;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cada mensagem do catálogo tem um exemplo em {@code docs/contracts/}, e o exemplo casa exatamente com o record:
 * desserializa sem campo desconhecido e tem os mesmos campos que o record gera. Assim a documentação compartilhada
 * com o Billing e o Execution não diverge do código.
 */
class MessageContractsTest {
    private static final Path CONTRACTS = Path.of("docs", "contracts");
    private static final JsonMapper STRICT = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    static Stream<Arguments> catalog() {
        return Stream.of(
                folder("commands", CommandPayload.class),
                folder("replies", ReplyPayload.class),
                folder("events", EventPayload.class)
        ).flatMap(s -> s);
    }

    private static Stream<Arguments> folder(String folder, Class<?> sealedType) {
        return Stream.of(sealedType.getPermittedSubclasses()).map(type -> Arguments.of(folder, type));
    }

    @ParameterizedTest(name = "{0}/{1}")
    @MethodSource("catalog")
    void exampleShouldMatchRecord(String folder, Class<?> type) throws IOException {
        var file = CONTRACTS.resolve(folder).resolve(type.getSimpleName() + ".json");
        assertThat(file).exists();

        JsonNode envelope = STRICT.readTree(Files.readString(file));
        assertThat(envelope.get("type").asString()).isEqualTo(type.getSimpleName());
        assertThat(envelope.get("version").asInt()).isEqualTo(MessageCatalog.CONTRACT_VERSION);
        assertThat(fieldNames(envelope)).containsExactlyInAnyOrder("messageId", "type", "version", "sagaId",
                "correlationId", "occurredAt", "source", "payload");

        var payload = STRICT.treeToValue(envelope.get("payload"), type);
        JsonNode roundTrip = STRICT.valueToTree(payload);
        assertThat(fieldNames(roundTrip)).isEqualTo(fieldNames(envelope.get("payload")));
    }

    @ParameterizedTest(name = "{0}")
    @org.junit.jupiter.params.provider.ValueSource(strings = {"commands", "replies", "events"})
    void noOrphanExamples(String folder) throws IOException {
        try (var files = Files.list(CONTRACTS.resolve(folder))) {
            var known = catalog().map(a -> ((Class<?>) a.get()[1]).getSimpleName() + ".json").toList();
            var names = files.map(f -> f.getFileName().toString()).toList();
            assertThat(names).isNotEmpty().allMatch(known::contains);
        }
    }

    private static Set<String> fieldNames(JsonNode node) {
        var names = new HashSet<String>();
        node.propertyNames().forEach(names::add);
        return names;
    }
}
