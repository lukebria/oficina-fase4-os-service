package br.com.oficina.osservice.shared.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Beans da mensageria que existem sempre, com ou sem AWS (o outbox grava mesmo com a mensageria desligada). */
@Configuration
@EnableConfigurationProperties({MessagingProperties.class, SagaProperties.class})
public class MessagingConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
