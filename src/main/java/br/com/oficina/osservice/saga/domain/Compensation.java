package br.com.oficina.osservice.saga.domain;

import br.com.oficina.osservice.messaging.domain.contract.CancelarDiagnostico;
import br.com.oficina.osservice.messaging.domain.contract.CancelarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.EstornarPagamento;
import br.com.oficina.osservice.messaging.domain.contract.LiberarReserva;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoEstornado;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import br.com.oficina.osservice.messaging.domain.contract.ReservaLiberada;

import java.util.Optional;
import java.util.stream.Stream;

/** Comando de compensação e a resposta que o confirma. */
public enum Compensation {
    CANCELAR_DIAGNOSTICO(DiagnosticoCancelado.class),
    CANCELAR_ORCAMENTO(OrcamentoCancelado.class),
    LIBERAR_RESERVA(ReservaLiberada.class),
    ESTORNAR_PAGAMENTO(PagamentoEstornado.class);

    private final Class<? extends ReplyPayload> confirmation;

    Compensation(Class<? extends ReplyPayload> confirmation) {
        this.confirmation = confirmation;
    }

    public static Optional<Compensation> confirmedBy(ReplyPayload reply) {
        return Stream.of(values()).filter(c -> c.confirmation.isInstance(reply)).findFirst();
    }

    CommandPayload command(Long osId, String budgetId, String paymentId, String reason) {
        return switch (this) {
            case CANCELAR_DIAGNOSTICO -> new CancelarDiagnostico(osId, reason);
            case CANCELAR_ORCAMENTO -> new CancelarOrcamento(osId, budgetId, reason);
            case LIBERAR_RESERVA -> new LiberarReserva(osId, reason);
            case ESTORNAR_PAGAMENTO -> new EstornarPagamento(osId, budgetId, paymentId, reason);
        };
    }
}
