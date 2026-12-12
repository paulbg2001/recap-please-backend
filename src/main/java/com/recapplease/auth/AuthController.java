package com.recapplease.auth;

import com.recapplease.account.DemoAccount;
import com.recapplease.account.DemoAccounts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The only way to get a token, sent afterwards as {@code Authorization: Bearer <token>}. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthenticationManager authentication;
    private final Tokens tokens;

    AuthController(AuthenticationManager authentication, Tokens tokens) {
        this.authentication = authentication;
        this.tokens = tokens;
    }

    /** BCrypt reads at most 72 bytes of a password. */
    record LoginRequest(@NotBlank @Size(max = 100) String username, @NotBlank @Size(max = 72) String password) {

        @Override
        public String toString() {
            return "LoginRequest[username=" + username + "]";
        }
    }

    /** account: null for guests and organizers. */
    record Session(String token, Role role, DemoAccount account) {
    }

    @PostMapping("/login")
    Session login(@RequestBody @Valid LoginRequest request) {
        String username;
        boolean organizer;
        try {
            Authentication user = authentication.authenticate(UsernamePasswordAuthenticationToken
                    .unauthenticated(request.username().strip(), request.password()));
            username = user.getName();
            organizer = user.getAuthorities().stream()
                    .anyMatch(a -> ("ROLE_" + Role.ORGANIZER).equals(a.getAuthority()));
        } catch (AuthenticationException e) {
            // The same answer for an unknown user and a wrong password
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong username or password");
        }
        if (organizer) {
            return new Session(tokens.issue("organizer", Role.ORGANIZER), Role.ORGANIZER, null);
        }
        DemoAccount account = DemoAccounts.findByUsername(username).orElseThrow();
        return new Session(tokens.issue(account.id(), Role.FAN), Role.FAN, account);
    }

    @PostMapping("/guest")
    Session guest() {
        return new Session(tokens.issueForGuest(), Role.FAN, null);
    }
}
