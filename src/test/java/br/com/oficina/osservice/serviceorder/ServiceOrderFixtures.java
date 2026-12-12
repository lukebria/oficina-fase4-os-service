package br.com.oficina.osservice.serviceorder;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

import java.math.BigDecimal;

/** Leva uma OS recém-criada (RECEBIDA) até o status desejado pelo mesmo caminho que a saga percorre. */
public final class ServiceOrderFixtures {
    public static final String BUDGET_ID = "BUD-TESTE-1";
    public static final BigDecimal BUDGET_TOTAL = new BigDecimal("330.00");

    private ServiceOrderFixtures() {}

    public static ServiceOrder advanceTo(ServiceOrder order, ServiceOrderStatus target) {
        switch (target) {
            case RECEBIDA -> { /* estado inicial */ }
            case EM_DIAGNOSTICO -> order.startDiagnosis();
            case AGUARDANDO_APROVACAO -> {
                advanceTo(order, ServiceOrderStatus.EM_DIAGNOSTICO);
                order.registerDiagnosis("Troca de óleo e filtro");
                order.registerBudget(BUDGET_ID, BUDGET_TOTAL);
            }
            case AGUARDANDO_PAGAMENTO -> {
                advanceTo(order, ServiceOrderStatus.AGUARDANDO_APROVACAO);
                order.approveBudget();
            }
            case EM_EXECUCAO -> {
                advanceTo(order, ServiceOrderStatus.AGUARDANDO_PAGAMENTO);
                order.registerPayment("APROVADO");
                order.startExecution();
            }
            case FINALIZADA -> {
                advanceTo(order, ServiceOrderStatus.EM_EXECUCAO);
                order.finishExecution();
            }
            case ENTREGUE -> {
                advanceTo(order, ServiceOrderStatus.FINALIZADA);
                order.deliver();
            }
            case RECUSADA -> {
                advanceTo(order, ServiceOrderStatus.AGUARDANDO_APROVACAO);
                order.rejectBudget("Cliente recusou o orçamento.");
            }
            case CANCELADA -> {
                advanceTo(order, ServiceOrderStatus.AGUARDANDO_PAGAMENTO);
                order.cancel("Pagamento recusado.");
            }
        }
        return order;
    }
}
