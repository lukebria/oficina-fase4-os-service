package br.com.oficina.osservice.saga.domain;

import java.math.BigDecimal;

/** Mudança que a saga pede na OS; o orquestrador aplica na ordem em que vieram. */
public sealed interface OrderUpdate {

    /** RECEBIDA → EM_DIAGNOSTICO. */
    record StartDiagnosis() implements OrderUpdate {
    }

    /** Grava o diagnóstico (sem mudar o status). */
    record RegisterDiagnosis(String diagnosis) implements OrderUpdate {
    }

    /** EM_DIAGNOSTICO → AGUARDANDO_APROVACAO, com o resumo do orçamento. */
    record RegisterBudget(String budgetId, BigDecimal total) implements OrderUpdate {
    }

    /** AGUARDANDO_APROVACAO → AGUARDANDO_PAGAMENTO. */
    record ApproveBudget() implements OrderUpdate {
    }

    /** Situação do pagamento (sem mudar o status). */
    record RegisterPayment(String paymentStatus) implements OrderUpdate {
    }

    /** AGUARDANDO_PAGAMENTO → EM_EXECUCAO. */
    record StartExecution() implements OrderUpdate {
    }

    /** EM_EXECUCAO → FINALIZADA. */
    record FinishExecution() implements OrderUpdate {
    }

    /** AGUARDANDO_APROVACAO → RECUSADA. */
    record RejectBudget(String reason) implements OrderUpdate {
    }

    /** Qualquer estado intermediário → CANCELADA. */
    record Cancel(String reason) implements OrderUpdate {
    }
}
