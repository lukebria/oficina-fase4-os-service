package br.com.oficina.osservice.messaging.domain.contract;

import java.util.List;

/** Comando ao Billing: gera o orçamento a partir dos itens do diagnóstico (preços vêm do catálogo do Execution). */
public record GerarOrcamento(Long osId, String osCode, CustomerInfo customer, List<BudgetItem> items) implements CommandPayload {
    public GerarOrcamento {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
