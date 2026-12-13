package ru.lenta.spring.bank.accounts.config;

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
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Map;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain accountsSecurity(HttpSecurity http) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/accounts/me", "/api/accounts/recipients")
                        .access((authentication, request) -> new AuthorizationDecision(canReadProfile(authentication.get())))
                        .requestMatchers(HttpMethod.PUT, "/api/accounts/me")
                        .access((authentication, request) -> new AuthorizationDecision(canReadProfile(authentication.get())))
                        .requestMatchers(HttpMethod.POST, "/internal/accounts/cash")
                        .access((authentication, request) -> new AuthorizationDecision(
                                hasClientRole(authentication.get(), "cash", "adjust-balance")))
                        .requestMatchers(HttpMethod.POST, "/internal/accounts/transfers")
                        .access((authentication, request) -> new AuthorizationDecision(
                                hasClientRole(authentication.get(), "transfer", "transfer-balance")))
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
                .build();
    }

    private boolean canReadProfile(Authentication authentication) {
        return authentication instanceof JwtAuthenticationToken token
                && StringUtils.hasText(token.getToken().getClaimAsString("preferred_username"))
                && hasClientRole(authentication, "front-ui", "profile");
    }

    private boolean hasClientRole(Authentication authentication, String client, String role) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            return false;
        }
        var jwt = token.getToken();
        return client.equals(jwt.getClaimAsString("azp"))
                && jwt.getClaim("resource_access") instanceof Map<?, ?> resources
                && resources.get("accounts") instanceof Map<?, ?> accounts
                && accounts.get("roles") instanceof Collection<?> roles
                && roles.contains(role);
    }
}
