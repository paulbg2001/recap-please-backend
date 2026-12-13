package com.recapplease.auth;

import com.recapplease.account.DemoAccounts;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

/** Who may call what. CORS is answered before this, by CorsConfig. */
@Configuration
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        String fan = Role.FAN.name();
        String organizer = Role.ORGANIZER.name();
        AuthenticationEntryPoint unauthorized = (request, response, e) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            error(response, HttpServletResponse.SC_UNAUTHORIZED, "Log in first");
        };
        AccessDeniedHandler forbidden = (request, response, e) ->
                error(response, HttpServletResponse.SC_FORBIDDEN, "Not allowed");

        return http
                // No cookies: another site cannot make the browser send the token
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(routes -> routes
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/guest").permitAll()
                        // Opened by browsers and chat apps, which have no token. Serves shared recaps only
                        .requestMatchers("/r/**").permitAll()
                        // The festival map image (M1): loaded by an <img>, which can't send a token
                        .requestMatchers(HttpMethod.GET, "/api/map/image").permitAll()
                        // Prize pictures (M6), also in an <img>
                        .requestMatchers(HttpMethod.GET, "/api/prizes/*/image").permitAll()
                        .requestMatchers("/api/admin/**").hasRole(organizer)
                        .requestMatchers(HttpMethod.GET, "/api/diagnostics").hasRole(organizer)
                        .requestMatchers(HttpMethod.POST, "/api/diagnostics").hasRole(fan)
                        .requestMatchers(HttpMethod.GET, "/api/stages", "/api/lineup", "/api/setlists", "/api/map", "/api/stats/personas",
                                "/api/raffle", "/api/recap/settings")
                        .hasAnyRole(fan, organizer)
                        .requestMatchers("/api/match", "/api/recaps", "/api/recaps/**").hasRole(fan)
                        .requestMatchers(HttpMethod.POST, "/api/checkins").hasRole(fan)
                        .requestMatchers(HttpMethod.GET, "/api/wallets/*").hasRole(fan)
                        .requestMatchers(HttpMethod.POST, "/api/wallets/*/raffle").hasRole(fan)
                        .requestMatchers(HttpMethod.POST, "/api/votes").hasRole(fan)
                        .requestMatchers(HttpMethod.GET, "/api/votes/mine", "/api/votes/options").hasRole(fan)
                        .requestMatchers(HttpMethod.POST, "/api/priority-access").hasRole(fan)
                        .requestMatchers(HttpMethod.GET, "/api/profile/me", "/api/twins/inbox").hasRole(fan)
                        .requestMatchers(HttpMethod.PUT, "/api/profile/me").hasRole(fan)
                        .requestMatchers(HttpMethod.POST, "/api/twins/inbox/*").hasRole(fan)
                        // A new route stays closed until it is listed above
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(roleConverter())))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(Tokens tokens) {
        return tokens.decoder();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** The demo fans and one organizer. Nobody can sign up, so there is nothing to keep in the database. */
    @Bean
    UserDetailsService users(AuthProperties properties, PasswordEncoder encoder) {
        List<UserDetails> users = new ArrayList<>();
        DemoAccounts.all().forEach(account -> users.add(User.withUsername(account.username())
                .password(encoder.encode(properties.demoPassword())).roles(Role.FAN.name()).build()));

        String password = properties.organizerPassword();
        if (password == null || password.isBlank()) {
            password = UUID.randomUUID().toString();
            log.warn("ORGANIZER_PASSWORD is not set. Until restart, user '{}' has the password: {}",
                    properties.organizerUsername(), password);
        }
        users.add(User.withUsername(properties.organizerUsername())
                .password(encoder.encode(password)).roles(Role.ORGANIZER.name()).build());
        return new InMemoryUserDetailsManager(users);
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    private static JwtAuthenticationConverter roleConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(Tokens.ROLE_CLAIM);
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    private static void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }
}
