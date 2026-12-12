package br.com.oficina.osservice.serviceorder.adapter.in.web;

import br.com.oficina.osservice.serviceorder.application.port.in.PublicServiceOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rotas protegidas pelo fluxo de autenticação via CPF (token emitido pela Function Serverless externa) — ver
 * docs/architecture.md, seção Segurança. O documento do cliente autenticado vem sempre do {@code Authentication}
 * (subject do JWT), nunca de um parâmetro de request: assim um cliente só consegue consultar a própria OS, mesmo
 * de posse de um token válido. Na Fase 4 a aprovação do orçamento pelo cliente fica no Billing Service.
 */
@Tag(name = "Público", description = "Consulta da OS pelo cliente (JWT de cliente)")
@RestController
@Validated
@RequestMapping("/api/public/service-orders")
public class PublicServiceOrderController {
    private final PublicServiceOrderUseCase publicServiceOrderUseCase;

    public PublicServiceOrderController(PublicServiceOrderUseCase publicServiceOrderUseCase) {
        this.publicServiceOrderUseCase = publicServiceOrderUseCase;
    }

    @GetMapping("/{code}")
    @Operation(summary = "Consulta pública de OS por código, autenticado via CPF (Bearer token)")
    public PublicServiceOrderResponseDto status(@PathVariable String code) {
        return PublicServiceOrderResponseDto.from(publicServiceOrderUseCase.findByCode(code, authenticatedDocument()));
    }

    private String authenticatedDocument() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
