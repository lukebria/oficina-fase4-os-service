package br.com.oficina.osservice.messaging.adapter.out.aws;

import br.com.oficina.osservice.messaging.application.port.out.MessageTransportPort;
import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.shared.config.MessagingProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Envio para SQS FIFO (comandos) e SNS FIFO (eventos). {@code MessageGroupId} = grupo do outbox (sagaId ou osId);
 * {@code MessageDeduplicationId} = messageId, para o SQS descartar reenvios do relay em até 5 minutos. Os atributos
 * {@code type}, {@code correlationId} e {@code traceparent} permitem filtrar e rastrear sem abrir o corpo.
 */
@Component
@ConditionalOnProperty(prefix = "app.messaging", name = "enabled", havingValue = "true")
public class SqsSnsMessageTransport implements MessageTransportPort {
    static final String ATTR_TYPE = "type";
    static final String ATTR_CORRELATION_ID = "correlationId";
    static final String ATTR_TRACEPARENT = "traceparent";
    private static final String STRING = "String";

    private final SqsClient sqs;
    private final SnsClient sns;
    private final QueueUrlResolver queueUrls;
    private final MessagingProperties properties;

    public SqsSnsMessageTransport(SqsClient sqs, SnsClient sns, QueueUrlResolver queueUrls,
                                  MessagingProperties properties) {
        this.sqs = sqs;
        this.sns = sns;
        this.queueUrls = queueUrls;
        this.properties = properties;
    }

    @Override
    public void send(OutboxMessage message) {
        var attributes = attributes(message);
        if (message.getDestination().kind() == Destination.Kind.TOPIC) {
            publishToTopic(message, attributes);
        } else {
            sendToQueue(message, attributes);
        }
    }

    private void sendToQueue(OutboxMessage message, Map<String, String> attributes) {
        Map<String, MessageAttributeValue> sqsAttributes = new LinkedHashMap<>();
        attributes.forEach((name, value) -> sqsAttributes.put(name,
                MessageAttributeValue.builder().dataType(STRING).stringValue(value).build()));
        sqs.sendMessage(SendMessageRequest.builder()
                .queueUrl(queueUrls.urlOf(message.getDestination()))
                .messageBody(message.getBody())
                .messageGroupId(message.getGroupId())
                .messageDeduplicationId(message.getMessageId().toString())
                .messageAttributes(sqsAttributes)
                .build());
    }

    private void publishToTopic(OutboxMessage message, Map<String, String> attributes) {
        if (!StringUtils.hasText(properties.eventsTopicArn())) {
            throw new IllegalStateException("app.messaging.events-topic-arn (OS_EVENTS_TOPIC_ARN) não configurado");
        }
        Map<String, software.amazon.awssdk.services.sns.model.MessageAttributeValue> snsAttributes = new LinkedHashMap<>();
        attributes.forEach((name, value) -> snsAttributes.put(name,
                software.amazon.awssdk.services.sns.model.MessageAttributeValue.builder()
                        .dataType(STRING).stringValue(value).build()));
        sns.publish(PublishRequest.builder()
                .topicArn(properties.eventsTopicArn())
                .message(message.getBody())
                .messageGroupId(message.getGroupId())
                .messageDeduplicationId(message.getMessageId().toString())
                .messageAttributes(snsAttributes)
                .build());
    }

    private static Map<String, String> attributes(OutboxMessage message) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put(ATTR_TYPE, message.getMessageType());
        if (StringUtils.hasText(message.getCorrelationId())) {
            attributes.put(ATTR_CORRELATION_ID, message.getCorrelationId());
        }
        if (StringUtils.hasText(message.getTraceparent())) {
            attributes.put(ATTR_TRACEPARENT, message.getTraceparent());
        }
        return attributes;
    }
}
