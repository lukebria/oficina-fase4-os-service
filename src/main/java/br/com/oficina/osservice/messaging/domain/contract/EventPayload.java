package br.com.oficina.osservice.messaging.domain.contract;

/** Eventos de domínio que o OS Service publica no tópico {@code os-events}. O nome do tipo na mensagem é o nome simples do record (contrato v1). */
public sealed interface EventPayload permits
        OrdemServicoStatusAlterado {
}
