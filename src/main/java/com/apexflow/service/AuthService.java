package com.apexflow.service;

import com.apexflow.dto.LoginRequest;
import com.apexflow.dto.LoginResponse;
import com.apexflow.model.User;
import com.apexflow.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final String CREDENZIALI_NON_VALIDE = "Email o password non validi";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final Duration ttl;
    private final String hashFittizio;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
                       @Value("${apexflow.jwt.ttl:PT2H}") Duration ttl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.ttl = ttl;
        this.hashFittizio = passwordEncoder.encode("hash-fittizio-per-tempi-uniformi");
    }

    public LoginResponse login(LoginRequest request) {
        String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        String password = request.password() == null ? "" : request.password();

        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        String hash = user == null || user.getPassword() == null ? hashFittizio : user.getPassword();
        boolean valida = passwordEncoder.matches(password, hash);
        if (user == null || user.getPassword() == null || !valida) {
            throw new BadCredentialsException(CREDENZIALI_NON_VALIDE);
        }

        Instant ora = Instant.now();
        Instant scadenza = ora.plus(ttl);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", Objects.requireNonNullElse(user.getRole(), "user"))
                .issuedAt(ora)
                .expiresAt(scadenza)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, scadenza, user);
    }
}
