package br.com.oficina.osservice.auth.application.port.in;

public interface AuthUseCase {
    AuthResult login(LoginCommand command);
}
