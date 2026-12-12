package br.com.oficina.osservice.serviceorder.adapter.in.web;

import br.com.oficina.osservice.serviceorder.application.port.in.ServiceOrderUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Ordens de serviço", description = "Abertura (inicia a saga), consulta, histórico e entrega")
@RestController
@RequestMapping("/api/service-orders")
public class ServiceOrderController {
    private final ServiceOrderUseCase serviceOrderUseCase;

    public ServiceOrderController(ServiceOrderUseCase serviceOrderUseCase) {
        this.serviceOrderUseCase = serviceOrderUseCase;
    }

    @GetMapping
    @Operation(summary = "Lista ordens de serviço. Por padrão, lista apenas as ativas, ordenadas por prioridade de " +
            "status (Em Execução > Aguardando Pagamento > Aguardando Aprovação > Diagnóstico > Recebida, mais antigas " +
            "primeiro) e excluindo Finalizada, Entregue, Recusada e Cancelada. Com all=true, lista todas as OS.")
    public List<ServiceOrderResponseDto> list(@RequestParam(defaultValue = "false") boolean all) {
        return serviceOrderUseCase.list(all).stream().map(ServiceOrderResponseDto::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Abre a ordem de serviço (status RECEBIDA) e inicia a saga: diagnóstico → orçamento → " +
            "aprovação → pagamento → execução")
    public ServiceOrderResponseDto create(@RequestBody @Valid CreateServiceOrderRequestDto request) {
        return ServiceOrderResponseDto.from(serviceOrderUseCase.create(request.toCommand()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalha ordem de serviço, com histórico de status e resumo do orçamento/pagamento")
    public ServiceOrderResponseDto findById(@PathVariable Long id) {
        return ServiceOrderResponseDto.from(serviceOrderUseCase.findById(id));
    }

    @PostMapping("/{id}/delivery")
    @Operation(summary = "Registra a entrega do veículo ao cliente (FINALIZADA → ENTREGUE)")
    public ServiceOrderResponseDto deliver(@PathVariable Long id) {
        return ServiceOrderResponseDto.from(serviceOrderUseCase.deliver(id));
    }
}
