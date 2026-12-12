package br.com.oficina.osservice.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger do OS Service ({@code /os/swagger-ui.html}). O server é calculado pelo springdoc a partir da requisição,
 * então funciona tanto local quanto atrás do Kong (o context path {@code /os} já entra na URL).
 */
@Configuration
public class OpenApiConfig {
    static final String BEARER = "bearerAuth";
    static final String INTERNAL_KEY = "internalApiKey";

    @Bean
    OpenAPI osServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("OS Service - Oficina (Tech Challenge Fase 4)")
                        .version("1.0.0")
                        .description("Ordens de serviço, clientes, veículos, login interno e orquestrador da Saga "
                                + "(diagnóstico, orçamento, aprovação, pagamento e execução coordenados com o Billing e o "
                                + "Execution por SQS/SNS FIFO). Use o token de POST /api/auth/login no botão Authorize. "
                                + "A consulta pública usa o JWT de cliente da Lambda; o endpoint interno, o cabeçalho "
                                + "X-Internal-Api-Key."))
                .addSecurityItem(new SecurityRequirement().addList(BEARER))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .name(BEARER)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes(INTERNAL_KEY, new SecurityScheme()
                                .name("X-Internal-Api-Key")
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)));
    }
}
