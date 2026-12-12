package br.com.oficina.osservice.saga.bdd;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

/**
 * Contexto Spring dos cenários: a aplicação inteira com H2, mensageria desligada (nada vai para a AWS; os comandos
 * ficam no outbox, onde os cenários conferem) e um relógio controlável para vencer os prazos da saga.
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(CucumberSpringConfiguration.ClockConfig.class)
public class CucumberSpringConfiguration {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock bddClock() {
            return new MutableClock(Instant.now());
        }
    }
}
