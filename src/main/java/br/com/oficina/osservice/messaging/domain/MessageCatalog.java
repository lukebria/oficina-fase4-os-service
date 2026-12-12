package br.com.oficina.osservice.messaging.domain;

import br.com.oficina.osservice.messaging.domain.contract.CancelarDiagnostico;
import br.com.oficina.osservice.messaging.domain.contract.CancelarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoConcluido;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoIniciado;
import br.com.oficina.osservice.messaging.domain.contract.EstornarPagamento;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFalhou;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFinalizada;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoIniciada;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.messaging.domain.contract.GerarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.IniciarDiagnostico;
import br.com.oficina.osservice.messaging.domain.contract.LiberarReserva;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoAprovado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoGerado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoConfirmado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoEstornado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import br.com.oficina.osservice.messaging.domain.contract.ReservaLiberada;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Catálogo v1 das mensagens do OS Service (plano 04.3): o nome do tipo no envelope é o nome simples do record, e
 * cada comando tem um destino fixo. Os exemplos JSON de {@code docs/contracts/} são validados contra este catálogo.
 */
public final class MessageCatalog {
    /** Versão do contrato gravada no envelope. */
    public static final int CONTRACT_VERSION = 1;

    private static final Map<Class<? extends CommandPayload>, Destination> COMMAND_DESTINATIONS = Map.of(
            IniciarDiagnostico.class, Destination.EXECUTION_COMMANDS,
            CancelarDiagnostico.class, Destination.EXECUTION_COMMANDS,
            ExecutarServico.class, Destination.EXECUTION_COMMANDS,
            LiberarReserva.class, Destination.EXECUTION_COMMANDS,
            GerarOrcamento.class, Destination.BILLING_COMMANDS,
            CancelarOrcamento.class, Destination.BILLING_COMMANDS,
            EstornarPagamento.class, Destination.BILLING_COMMANDS);

    private static final Map<String, Class<? extends ReplyPayload>> REPLY_TYPES = Stream.<Class<? extends ReplyPayload>>of(
                    DiagnosticoIniciado.class, DiagnosticoConcluido.class, DiagnosticoCancelado.class, ExecucaoIniciada.class,
                    ExecucaoFinalizada.class, ExecucaoFalhou.class, ReservaLiberada.class, OrcamentoGerado.class,
                    OrcamentoAprovado.class, OrcamentoRecusado.class, PagamentoConfirmado.class,
                    PagamentoRecusado.class, OrcamentoCancelado.class, PagamentoEstornado.class)
            .collect(Collectors.toUnmodifiableMap(Class::getSimpleName, Function.identity()));

    private MessageCatalog() {
    }

    public static String typeName(Object payload) {
        return payload.getClass().getSimpleName();
    }

    public static Destination destinationOf(CommandPayload command) {
        return COMMAND_DESTINATIONS.get(command.getClass());
    }

    public static Optional<Class<? extends ReplyPayload>> replyClass(String typeName) {
        return Optional.ofNullable(typeName).map(REPLY_TYPES::get);
    }

    public static Map<Class<? extends CommandPayload>, Destination> commandDestinations() {
        return COMMAND_DESTINATIONS;
    }

    public static Map<String, Class<? extends ReplyPayload>> replyTypes() {
        return REPLY_TYPES;
    }
}
