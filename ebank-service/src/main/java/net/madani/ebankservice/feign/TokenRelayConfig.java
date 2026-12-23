package net.madani.ebankservice.feign;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

// Transmet le jeton de l'utilisateur a customer-service, qui applique ses propres droits.
// Volontairement sans @Configuration : ne s'applique qu'aux clients Feign qui la declarent.
public class TokenRelayConfig {

    @Bean
    RequestInterceptor tokenRelayInterceptor() {
        return template -> {
            if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
                template.header("Authorization", "Bearer " + token.getToken().getTokenValue());
            }
        };
    }
}
