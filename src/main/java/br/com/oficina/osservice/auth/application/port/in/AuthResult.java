package br.com.oficina.osservice.auth.application.port.in;

import br.com.oficina.osservice.auth.domain.User;

public record AuthResult(String token, User user) {}
