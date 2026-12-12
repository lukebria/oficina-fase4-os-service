package br.com.oficina.osservice.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.SnsClientBuilder;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

import java.net.URI;

/**
 * Clientes AWS SDK v2 e agendamentos da mensageria, só com {@code app.messaging.enabled=true}. Credenciais pela
 * cadeia padrão: no EKS do Learner Lab, a {@code LabRole} do nó via IMDS (hop limit 2, plano 02).
 * {@code endpointOverride} existe para apontar para um LocalStack, se um dia for usado.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.messaging", name = "enabled", havingValue = "true")
public class AwsMessagingConfig {

    @Bean(destroyMethod = "close")
    SqsClient sqsClient(MessagingProperties properties) {
        SqsClientBuilder builder = SqsClient.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.builder().build());
        if (StringUtils.hasText(properties.endpointOverride())) {
            builder.endpointOverride(URI.create(properties.endpointOverride()));
        }
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    SnsClient snsClient(MessagingProperties properties) {
        SnsClientBuilder builder = SnsClient.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.builder().build());
        if (StringUtils.hasText(properties.endpointOverride())) {
            builder.endpointOverride(URI.create(properties.endpointOverride()));
        }
        return builder.build();
    }
}
