package com.apexflow.config;

import com.apexflow.model.User;
import com.apexflow.repository.UserRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtEncoder jwtEncoder;

    private Long adminDemoId;
    private Long userDemoId;
    private Long marioId;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        adminDemoId = salva("admin@demo.com", "admin");
        userDemoId = salva("user@demo.com", "user");
        marioId = salva("mario@esempio.it", "user");
    }

    private Long salva(String email, String ruolo) {
        User u = new User();
        u.setEmail(email);
        u.setPassword("$2a$10$hashnonusatoneitest");
        u.setName(email);
        u.setRole(ruolo);
        return userRepository.save(u).getId();
    }

    private static RequestPostProcessor utente(Long id) {
        return jwt().jwt(j -> j.subject(id.toString()).claim("role", "user"))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static RequestPostProcessor admin(Long id) {
        return jwt().jwt(j -> j.subject(id.toString()).claim("role", "admin"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private String token(JwtEncoder encoder, Instant emissione, Instant scadenza) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(adminDemoId.toString()).claim("role", "admin")
                .issuedAt(emissione).expiresAt(scadenza).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @Test
    void senzaTokenRisponde401() throws Exception {
        mockMvc.perform(get("/api/customers")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenValidoAccettato() throws Exception {
        String valido = token(jwtEncoder, Instant.now(), Instant.now().plusSeconds(600));
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + valido))
                .andExpect(status().isOk());
    }

    @Test
    void tokenFirmatoMaleRisponde401() throws Exception {
        byte[] altro = "un-altro-segreto-lungo-almeno-trentadue-byte".getBytes(StandardCharsets.UTF_8);
        JwtEncoder falsario = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(altro, "HmacSHA256")));
        String falso = token(falsario, Instant.now(), Instant.now().plusSeconds(600));
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + falso))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenScadutoRisponde401() throws Exception {
        String scaduto = token(jwtEncoder, Instant.now().minusSeconds(3600), Instant.now().minusSeconds(600));
        mockMvc.perform(get("/api/customers").header("Authorization", "Bearer " + scaduto))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userNonVedeListaUtenti() throws Exception {
        mockMvc.perform(get("/api/users").with(utente(marioId))).andExpect(status().isForbidden());
    }

    @Test
    void userLeggeIlProprioProfilo() throws Exception {
        mockMvc.perform(get("/api/users/" + marioId).with(utente(marioId))).andExpect(status().isOk());
    }

    @Test
    void userNonLeggeProfiloAltrui() throws Exception {
        mockMvc.perform(get("/api/users/" + adminDemoId).with(utente(marioId))).andExpect(status().isForbidden());
    }

    @Test
    void userAggiornaIlProprioNome() throws Exception {
        mockMvc.perform(patch("/api/users/" + marioId).with(utente(marioId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Mario\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void userNonSiPromuoveAdmin() throws Exception {
        mockMvc.perform(patch("/api/users/" + marioId).with(utente(marioId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"admin\"}"))
                .andExpect(status().isForbidden());
        assertThat(userRepository.findById(marioId).orElseThrow().getRole()).isEqualTo("user");
    }

    @Test
    void userNonCreaUtenti() throws Exception {
        mockMvc.perform(post("/api/users").with(utente(marioId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@x.it\",\"password\":\"p\",\"name\":\"X\",\"role\":\"admin\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminNonCancellaAccountDemo() throws Exception {
        mockMvc.perform(delete("/api/users/" + adminDemoId).with(admin(adminDemoId))).andExpect(status().isForbidden());
        assertThat(userRepository.existsById(adminDemoId)).isTrue();
    }

    @Test
    void adminNonCambiaRuoloPasswordOEmailDemo() throws Exception {
        for (String corpo : new String[]{"{\"role\":\"admin\"}", "{\"password\":\"nuova\"}", "{\"email\":\"altro@demo.com\"}"}) {
            mockMvc.perform(patch("/api/users/" + userDemoId).with(admin(adminDemoId))
                            .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isForbidden());
        }
        User demo = userRepository.findById(userDemoId).orElseThrow();
        assertThat(demo.getRole()).isEqualTo("user");
        assertThat(demo.getEmail()).isEqualTo("user@demo.com");
    }

    @Test
    void adminGestisceUtentiNonDemo() throws Exception {
        mockMvc.perform(post("/api/users").with(admin(adminDemoId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nuovo@esempio.it\",\"password\":\"p\",\"name\":\"N\",\"role\":\"user\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/users/" + marioId).with(admin(adminDemoId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"admin\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/users/" + marioId).with(admin(adminDemoId))).andExpect(status().isNoContent());
    }

    @Test
    void userUsaClientiOrdiniProdotti() throws Exception {
        mockMvc.perform(get("/api/orders").with(utente(marioId))).andExpect(status().isOk());
        mockMvc.perform(get("/api/customers").with(utente(marioId))).andExpect(status().isOk());
        mockMvc.perform(get("/api/products").with(utente(marioId))).andExpect(status().isOk());
    }

    @Test
    void creazioneConIdEsistenteNonSovrascriveIlDemo() throws Exception {
        mockMvc.perform(post("/api/users").with(admin(adminDemoId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + adminDemoId + ",\"email\":\"intruso@esempio.it\",\"password\":\"segreta1\",\"name\":\"X\",\"role\":\"user\"}"))
                .andExpect(status().isCreated());

        User demo = userRepository.findById(adminDemoId).orElseThrow();
        assertThat(demo.getEmail()).isEqualTo("admin@demo.com");
        assertThat(demo.getRole()).isEqualTo("admin");
        assertThat(userRepository.findByEmailIgnoreCase("intruso@esempio.it")).isPresent();
    }
}
