package br.com.oficina.osservice.serviceorder.domain;

import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceOrderStatusPolicyTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "RECEBIDA, EM_DIAGNOSTICO",
            "EM_DIAGNOSTICO, AGUARDANDO_APROVACAO",
            "AGUARDANDO_APROVACAO, AGUARDANDO_PAGAMENTO",
            "AGUARDANDO_APROVACAO, RECUSADA",
            "AGUARDANDO_PAGAMENTO, EM_EXECUCAO",
            "EM_EXECUCAO, FINALIZADA",
            "FINALIZADA, ENTREGUE",
            // compensações da saga
            "RECEBIDA, CANCELADA",
            "EM_DIAGNOSTICO, CANCELADA",
            "AGUARDANDO_APROVACAO, CANCELADA",
            "AGUARDANDO_PAGAMENTO, CANCELADA",
            "EM_EXECUCAO, CANCELADA"
    })
    void shouldAllowSagaTransitions(ServiceOrderStatus current, ServiceOrderStatus next) {
        assertThatCode(() -> ServiceOrderStatusPolicy.assertTransition(current, next)).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "RECEBIDA, ENTREGUE",
            "RECEBIDA, AGUARDANDO_APROVACAO",
            "AGUARDANDO_APROVACAO, EM_EXECUCAO",
            "FINALIZADA, CANCELADA",
            "ENTREGUE, CANCELADA",
            "RECUSADA, EM_EXECUCAO"
    })
    void shouldRejectTransitionsOutsideTheSagaFlow(ServiceOrderStatus current, ServiceOrderStatus next) {
        assertThatThrownBy(() -> ServiceOrderStatusPolicy.assertTransition(current, next))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Transição de status inválida")
                .satisfies(ex -> assertThat(((BusinessException) ex).getDetails()).containsKeys("current", "next", "allowed"));
    }

    @ParameterizedTest
    @EnumSource(value = ServiceOrderStatus.class, names = {"ENTREGUE", "RECUSADA", "CANCELADA"})
    void terminalStatusesShouldHaveNoTransitions(ServiceOrderStatus status) {
        assertThat(status.isTerminal()).isTrue();
        assertThat(ServiceOrderStatusPolicy.allowedTransitions(status)).isEmpty();
    }

    @Test
    void nonTerminalStatusesShouldAlwaysHaveAWayOut() {
        for (var status : ServiceOrderStatus.values()) {
            if (!status.isTerminal()) {
                assertThat(ServiceOrderStatusPolicy.allowedTransitions(status)).as(status.name()).isNotEmpty();
            }
        }
    }
}
