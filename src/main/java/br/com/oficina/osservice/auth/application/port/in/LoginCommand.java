package br.com.oficina.osservice.auth.application.port.in;

public record LoginCommand(String email, String password) {}
