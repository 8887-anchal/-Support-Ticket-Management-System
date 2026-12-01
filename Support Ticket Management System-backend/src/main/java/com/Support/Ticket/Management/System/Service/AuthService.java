package com.Support.Ticket.Management.System.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.Support.Ticket.Management.System.Entity.AppRole;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Entity.RefreshToken;
import com.Support.Ticket.Management.System.Repository.RefreshTokenRepository;
import com.Support.Ticket.Management.System.Repository.UserRepository;
import com.Support.Ticket.Management.System.Security.JwtService;

@Service
public class AuthService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final int maxFailedAttempts;
    private final int lockDurationMinutes;

    public AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            @Value("${app.security.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${app.security.lock-duration-minutes:15}") int lockDurationMinutes) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.maxFailedAttempts = Math.max(3, maxFailedAttempts);
        this.lockDurationMinutes = Math.max(1, lockDurationMinutes);
    }

    @Transactional
    public AuthResult register(String name, String email, String password) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        AppUser user = new AppUser();
        user.setName(name.trim());
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(AppRole.USER);
        user = users.save(user);
        return issueSession(user);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AuthResult login(String email, String password) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        AppUser existing = users.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (existing != null && !existing.isAccountNonLocked()) {
            throw new ResponseStatusException(HttpStatus.LOCKED,
                    "Account temporarily locked due to repeated failed sign-in attempts. Please try again later.");
        }
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(normalizedEmail, password));
        } catch (LockedException ex) {
            throw new ResponseStatusException(HttpStatus.LOCKED,
                    "Account temporarily locked due to repeated failed sign-in attempts. Please try again later.");
        } catch (AuthenticationException ex) {
            if (existing != null) {
                int attempts = existing.getFailedLoginAttempts() + 1;
                existing.setFailedLoginAttempts(attempts);
                if (attempts >= maxFailedAttempts) {
                    existing.setLockedUntil(Instant.now().plus(lockDurationMinutes, ChronoUnit.MINUTES));
                    users.save(existing);
                    throw new ResponseStatusException(HttpStatus.LOCKED,
                            "Account temporarily locked due to repeated failed sign-in attempts. Please try again later.");
                }
                users.save(existing);
            }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        AppUser user = existing != null ? existing
                : users.findByEmailIgnoreCase(normalizedEmail)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user = users.save(user);
        }
        return issueSession(user);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AuthResult refresh(String rawRefreshToken) {
        String hash = jwtService.hashToken(rawRefreshToken.trim());
        RefreshToken stored = refreshTokens.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token"));
        AppUser user = stored.getUser();

        if (stored.isRevoked()) {
            // Refresh token reuse indicates possible theft; revoke entire token family and active access tokens.
            refreshTokens.revokeAllActiveByUserId(user.getId());
            user.bumpTokenVersion();
            users.save(user);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has already been used");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevoked(true);
            refreshTokens.save(stored);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has expired");
        }
        if (!user.isEnabled() || !user.isAccountNonLocked()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is locked or disabled");
        }

        String nextRawToken = jwtService.generateOpaqueRefreshToken();
        String nextHash = jwtService.hashToken(nextRawToken);
        stored.setRevoked(true);
        stored.setReplacedByHash(nextHash);
        refreshTokens.save(stored);

        persistRefreshToken(user, nextHash);
        String accessToken = jwtService.generateToken(user);
        return new AuthResult(accessToken, nextRawToken, jwtService.getExpirationMs() / 1000L, user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = jwtService.hashToken(rawRefreshToken.trim());
        refreshTokens.findByTokenHash(hash).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokens.save(token);
        });
    }

    @Transactional
    public void logoutAll(AppUser actor) {
        AppUser user = users.findById(actor.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        refreshTokens.revokeAllActiveByUserId(user.getId());
        user.bumpTokenVersion();
        users.save(user);
    }

    @Transactional
    public AuthResult changePassword(AppUser actor, String currentPassword, String newPassword) {
        AppUser user = users.findById(actor.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must differ from current password");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        user.bumpTokenVersion();
        user = users.save(user);
        refreshTokens.revokeAllActiveByUserId(user.getId());
        return issueSession(user);
    }

    @Transactional
    public AppUser updateProfile(AppUser actor, String name) {
        AppUser user = users.findById(actor.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        user.setName(name.trim());
        return users.save(user);
    }

    private AuthResult issueSession(AppUser user) {
        String accessToken = jwtService.generateToken(user);
        String rawRefreshToken = jwtService.generateOpaqueRefreshToken();
        persistRefreshToken(user, jwtService.hashToken(rawRefreshToken));
        return new AuthResult(accessToken, rawRefreshToken, jwtService.getExpirationMs() / 1000L, user);
    }

    private void persistRefreshToken(AppUser user, String tokenHash) {
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(tokenHash);
        refreshToken.setExpiresAt(Instant.now().plusMillis(jwtService.getRefreshExpirationMs()));
        refreshTokens.save(refreshToken);
    }

    public record AuthResult(String token, String refreshToken, long expiresIn, AppUser user) {}
}
