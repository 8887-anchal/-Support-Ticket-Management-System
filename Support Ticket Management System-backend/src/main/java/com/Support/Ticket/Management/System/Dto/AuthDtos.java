package com.Support.Ticket.Management.System.Dto;

import com.Support.Ticket.Management.System.Validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 100) String name,
            @NotBlank @Email @Size(max = 190) String email,
            @NotBlank @StrongPassword String password
    ) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 190) String email,
            @NotBlank @Size(max = 72) String password
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record LogoutRequest(String refreshToken) {}

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 72) String currentPassword,
            @NotBlank @StrongPassword String newPassword
    ) {}

    public record UpdateProfileRequest(@NotBlank @Size(min = 2, max = 100) String name) {}

    public record UserResponse(Long id, String name, String email, String role) {}

    public record AuthResponse(String token, String refreshToken, long expiresIn, UserResponse user) {}
}
