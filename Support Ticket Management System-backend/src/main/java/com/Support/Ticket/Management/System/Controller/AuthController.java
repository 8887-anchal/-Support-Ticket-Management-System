package com.Support.Ticket.Management.System.Controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.Support.Ticket.Management.System.Dto.AuthDtos.AuthResponse;
import com.Support.Ticket.Management.System.Dto.AuthDtos.ChangePasswordRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.LoginRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.LogoutRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.RefreshRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.RegisterRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.UpdateProfileRequest;
import com.Support.Ticket.Management.System.Dto.AuthDtos.UserResponse;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Service.AuthService;
import jakarta.validation.Valid;

@RestController
@RequestMapping(path = "/api/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@Validated
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return response(authService.register(request.name(), request.email(), request.password()));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return response(authService.login(request.email(), request.password()));
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return response(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestBody(required = false) LogoutRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal AppUser user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        authService.logoutAll(user);
    }

    @PostMapping("/change-password")
    public AuthResponse changePassword(@AuthenticationPrincipal AppUser user,
            @Valid @RequestBody ChangePasswordRequest request) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return response(authService.changePassword(user, request.currentPassword(), request.newPassword()));
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AppUser user) {
        return userResponse(user);
    }

    @PutMapping("/me")
    public UserResponse updateProfile(@AuthenticationPrincipal AppUser user,
            @Valid @RequestBody UpdateProfileRequest request) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return userResponse(authService.updateProfile(user, request.name()));
    }

    private AuthResponse response(AuthService.AuthResult result) {
        return new AuthResponse(result.token(), result.refreshToken(), result.expiresIn(), userResponse(result.user()));
    }

    private UserResponse userResponse(AppUser user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
