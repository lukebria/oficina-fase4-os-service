package br.com.oficina.osservice.saga.adapter.in.scheduling;

import br.com.oficina.osservice.saga.application.SagaTimeoutHandler;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SagaTimeoutJobTest {

    @Test
    void shouldDelegateToTimeoutHandler() {
        var handler = mock(SagaTimeoutHandler.class);

        new SagaTimeoutJob(handler).checkDeadlines();

        verify(handler).handleOverdue();
    }
}
