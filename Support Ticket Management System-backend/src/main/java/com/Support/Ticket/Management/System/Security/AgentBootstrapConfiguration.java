package com.Support.Ticket.Management.System.Security;

import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.Support.Ticket.Management.System.Entity.AppRole;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Repository.UserRepository;

@Configuration
public class AgentBootstrapConfiguration {
    @Bean
    ApplicationRunner bootstrapAgent(UserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap-agent.email:}") String email,
            @Value("${app.bootstrap-agent.password:}") String password,
            @Value("${app.bootstrap-agent.name:}") String name) {
        return args -> {
            if (email.isBlank() || password.isBlank()) return;
            if (password.codePointCount(0, password.length()) < 12
                    || password.getBytes(StandardCharsets.UTF_8).length > 72
                    || !hasRequiredCharacterClasses(password)) {
                throw new IllegalStateException(
                        "Bootstrap agent password must be at least 12 characters, at most 72 UTF-8 bytes, and include uppercase, lowercase, digit, and special characters");
            }
            if (users.existsByEmailIgnoreCase(email)) return;
            AppUser agent = new AppUser();
            agent.setName(name.isBlank() ? email.substring(0, email.indexOf('@')) : name.trim());
            agent.setEmail(email.trim());
            agent.setPassword(passwordEncoder.encode(password));
            agent.setRole(AppRole.AGENT);
            users.save(agent);
        };
    }

    private boolean hasRequiredCharacterClasses(String password) {
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (int i = 0; i < password.length(); i++) {
            char character = password.charAt(i);
            if (Character.isUpperCase(character)) hasUpper = true;
            else if (Character.isLowerCase(character)) hasLower = true;
            else if (Character.isDigit(character)) hasDigit = true;
            else if (!Character.isWhitespace(character)) hasSpecial = true;
        }
        return hasUpper && hasLower && hasDigit && hasSpecial;
    }
}