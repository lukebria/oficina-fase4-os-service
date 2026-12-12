package br.com.oficina.osservice.saga.adapter.in.web;

import br.com.oficina.osservice.saga.application.port.in.SagaQueryUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Saga", description = "Estado, prazo, compensações e linha do tempo da saga de uma OS")
@RestController
@RequestMapping("/api/sagas")
public class SagaController {
    private final SagaQueryUseCase sagas;

    public SagaController(SagaQueryUseCase sagas) {
        this.sagas = sagas;
    }

    @GetMapping("/{osId}")
    @Operation(summary = "Estado da saga da OS: passo atual, prazo, compensações pendentes e linha do tempo "
            + "(comandos enviados, respostas recebidas ou ignoradas, prazos vencidos)")
    public SagaResponseDto findByServiceOrder(@PathVariable Long osId) {
        return SagaResponseDto.from(sagas.findByServiceOrder(osId));
    }
}
