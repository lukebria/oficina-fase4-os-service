package br.com.oficina.osservice.messaging.adapter.out.aws;

import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.shared.config.MessagingProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SqsSnsMessageTransportTest {
    private static final String TOPIC_ARN = "arn:aws:sns:us-east-1:536036031274:oficina-fase4-os-events-homolog.fifo";

    private final SqsClient sqs = mock(SqsClient.class);
    private final SnsClient sns = mock(SnsClient.class);

    private static MessagingProperties properties(String topicArn) {
        return new MessagingProperties(true, "homolog", "us-east-1", null, topicArn,
                new MessagingProperties.Outbox(1000, 50, 10), new MessagingProperties.Replies(20, 10, 5000),
                new MessagingProperties.Retention(7, 14));
    }

    private SqsSnsMessageTransport transport(String topicArn) {
        var props = properties(topicArn);
        return new SqsSnsMessageTransport(sqs, sns, new QueueUrlResolver(sqs, props), props);
    }

    private static OutboxMessage message(Destination destination, String traceparent) {
        return OutboxMessage.pending(UUID.fromString("00000000-0000-0000-0000-000000000001"), destination,
                "GerarOrcamento", UUID.randomUUID(), "saga-1", "corr-1", traceparent, "{\"x\":1}",
                Instant.parse("2026-12-12T12:00:00Z"));
    }

    @Test
    void shouldSendCommandToFifoQueueWithGroupDeduplicationAndAttributes() {
        when(sqs.getQueueUrl(any(GetQueueUrlRequest.class)))
                .thenReturn(GetQueueUrlResponse.builder().queueUrl("https://sqs/billing").build());

        transport(TOPIC_ARN).send(message(Destination.BILLING_COMMANDS, "00-trace-span-01"));

        var urlRequest = ArgumentCaptor.forClass(GetQueueUrlRequest.class);
        verify(sqs).getQueueUrl(urlRequest.capture());
        assertThat(urlRequest.getValue().queueName()).isEqualTo("oficina-fase4-billing-commands-homolog.fifo");

        var request = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs).sendMessage(request.capture());
        var sent = request.getValue();
        assertThat(sent.queueUrl()).isEqualTo("https://sqs/billing");
        assertThat(sent.messageBody()).isEqualTo("{\"x\":1}");
        assertThat(sent.messageGroupId()).isEqualTo("saga-1");
        assertThat(sent.messageDeduplicationId()).isEqualTo("00000000-0000-0000-0000-000000000001");
        assertThat(sent.messageAttributes().get("type").stringValue()).isEqualTo("GerarOrcamento");
        assertThat(sent.messageAttributes().get("correlationId").stringValue()).isEqualTo("corr-1");
        assertThat(sent.messageAttributes().get("traceparent").stringValue()).isEqualTo("00-trace-span-01");
        verify(sns, never()).publish(any(PublishRequest.class));
    }

    @Test
    void shouldPublishEventToFifoTopic() {
        transport(TOPIC_ARN).send(message(Destination.OS_EVENTS, null));

        var request = ArgumentCaptor.forClass(PublishRequest.class);
        verify(sns).publish(request.capture());
        var published = request.getValue();
        assertThat(published.topicArn()).isEqualTo(TOPIC_ARN);
        assertThat(published.messageGroupId()).isEqualTo("saga-1");
        assertThat(published.messageDeduplicationId()).isEqualTo("00000000-0000-0000-0000-000000000001");
        assertThat(published.messageAttributes()).containsKeys("type", "correlationId").doesNotContainKey("traceparent");
    }

    @Test
    void publishShouldFailWithoutTopicArn() {
        var transport = transport(" ");
        var event = message(Destination.OS_EVENTS, null);

        assertThatThrownBy(() -> transport.send(event)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void queueUrlShouldBeCachedAndOnlyQueuesResolved() {
        when(sqs.getQueueUrl(any(GetQueueUrlRequest.class)))
                .thenReturn(GetQueueUrlResponse.builder().queueUrl("https://sqs/replies").build());
        var resolver = new QueueUrlResolver(sqs, properties(TOPIC_ARN));

        assertThat(resolver.urlOf(Destination.OS_SAGA_REPLIES)).isEqualTo("https://sqs/replies");
        assertThat(resolver.urlOf(Destination.OS_SAGA_REPLIES)).isEqualTo("https://sqs/replies");
        verify(sqs, times(1)).getQueueUrl(any(GetQueueUrlRequest.class));
        assertThatThrownBy(() -> resolver.urlOf(Destination.OS_EVENTS)).isInstanceOf(IllegalArgumentException.class);
        assertThat(QueueUrlResolver.queueName(Destination.EXECUTION_COMMANDS, "prod"))
                .isEqualTo("oficina-fase4-execution-commands-prod.fifo");
    }
}
