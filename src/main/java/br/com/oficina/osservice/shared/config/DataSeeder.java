package br.com.oficina.osservice.shared.config;

import br.com.oficina.osservice.auth.application.port.out.UserRepositoryPort;
import br.com.oficina.osservice.auth.domain.User;
import br.com.oficina.osservice.shared.domain.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Cria o admin inicial. Catálogo de serviços e peças são semeados pelo Execution Service (Fase 4). */
@Configuration
public class DataSeeder {
    @Bean
    @Profile("!test")
    CommandLineRunner seedInitialData(
            UserRepositoryPort users,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.admin-email}") String adminEmail,
            @Value("${app.seed.admin-password}") String adminPassword
    ) {
        return args -> {
            if (!users.existsByEmail(adminEmail)) {
                users.save(new User("Administrador", adminEmail, passwordEncoder.encode(adminPassword), Role.ADMIN));
            }
        };
    }
}
