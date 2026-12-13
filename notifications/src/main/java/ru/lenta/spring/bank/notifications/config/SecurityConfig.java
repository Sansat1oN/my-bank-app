package ru.lenta.spring.bank.notifications.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

@Configuration
public class SecurityConfig {

    private static final Set<String> SENDERS = Set.of("accounts", "cash", "transfer");

    @Bean
    SecurityFilterChain notificationsSecurity(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.ignoringRequestMatchers("/internal/notifications"))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/internal/notifications")
                        .access((authentication, request) -> new AuthorizationDecision(canSend(authentication.get())))
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
                .build();
    }

    private boolean canSend(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            return false;
        }
        var jwt = token.getToken();
        return jwt.getClaim("azp") instanceof String client && SENDERS.contains(client)
                && jwt.getClaim("resource_access") instanceof Map<?, ?> resources
                && resources.get("notifications") instanceof Map<?, ?> notifications
                && notifications.get("roles") instanceof Collection<?> roles
                && roles.contains("send");
    }
}
