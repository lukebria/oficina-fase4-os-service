package br.com.oficina.osservice.messaging.domain.contract;

/** Dados do cliente enviados no {@link GerarOrcamento} (o Billing precisa do e-mail e do documento para o pagador). */
public record CustomerInfo(Long id, String name, String document, String email) {
}
