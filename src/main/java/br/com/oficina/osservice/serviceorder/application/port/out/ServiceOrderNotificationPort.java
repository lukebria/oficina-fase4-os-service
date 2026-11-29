package br.com.oficina.osservice.serviceorder.application.port.out;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;

public interface ServiceOrderNotificationPort {
    void notifyStatusChanged(ServiceOrder order);
}
