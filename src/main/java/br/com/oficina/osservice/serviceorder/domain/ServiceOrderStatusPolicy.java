package br.com.oficina.osservice.serviceorder.domain;

import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.AGUARDANDO_APROVACAO;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.AGUARDANDO_PAGAMENTO;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.CANCELADA;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.EM_DIAGNOSTICO;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.EM_EXECUCAO;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.ENTREGUE;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.FINALIZADA;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.RECEBIDA;
import static br.com.oficina.osservice.shared.domain.ServiceOrderStatus.RECUSADA;

/**
 * Transições permitidas (Fase 4). Fluxo da saga: RECEBIDA → EM_DIAGNOSTICO → AGUARDANDO_APROVACAO →
 * AGUARDANDO_PAGAMENTO → EM_EXECUCAO → FINALIZADA → ENTREGUE. Recusa do orçamento leva a RECUSADA; falhas
 * compensadas levam a CANCELADA a partir de qualquer estado intermediário (até EM_EXECUCAO).
 */
public final class ServiceOrderStatusPolicy {
    private static final Map<ServiceOrderStatus, List<ServiceOrderStatus>> ALLOWED = new EnumMap<>(ServiceOrderStatus.class);

    static {
        ALLOWED.put(RECEBIDA, List.of(EM_DIAGNOSTICO, CANCELADA));
        ALLOWED.put(EM_DIAGNOSTICO, List.of(AGUARDANDO_APROVACAO, CANCELADA));
        ALLOWED.put(AGUARDANDO_APROVACAO, List.of(AGUARDANDO_PAGAMENTO, RECUSADA, CANCELADA));
        ALLOWED.put(AGUARDANDO_PAGAMENTO, List.of(EM_EXECUCAO, CANCELADA));
        ALLOWED.put(EM_EXECUCAO, List.of(FINALIZADA, CANCELADA));
        ALLOWED.put(FINALIZADA, Collections.singletonList(ENTREGUE));
        ALLOWED.put(ENTREGUE, List.of());
        ALLOWED.put(RECUSADA, List.of());
        ALLOWED.put(CANCELADA, List.of());
    }

    private ServiceOrderStatusPolicy() {}

    public static void assertTransition(ServiceOrderStatus current, ServiceOrderStatus next) {
        var allowed = allowedTransitions(current);
        if (!allowed.contains(next)) {
            throw new BusinessException("Transição de status inválida: " + current + " -> " + next + ".", HttpStatus.UNPROCESSABLE_CONTENT,
                    Map.of("current", current.name(), "next", next.name(), "allowed", allowed));
        }
    }

    public static List<ServiceOrderStatus> allowedTransitions(ServiceOrderStatus current) {
        return ALLOWED.getOrDefault(current, List.of());
    }
}
