package br.com.oficina.osservice.auth.adapter.in.web;

import br.com.oficina.osservice.auth.application.port.in.AuthResult;
import br.com.oficina.osservice.shared.domain.Role;

public record AuthResponseDto(String token, UserView user) {
    public record UserView(Long id, String name, String email, Role role) {}

    public static AuthResponseDto from(AuthResult result) {
        var user = result.user();
        return new AuthResponseDto(result.token(), new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole()));
    }
}
