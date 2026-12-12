package com.apexflow.controller;

import com.apexflow.model.User;
import com.apexflow.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    private Long adminId;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        User u = new User();
        u.setEmail("admin@demo.com");
        u.setPassword(passwordEncoder.encode("password"));
        u.setName("Admin User");
        u.setRole("admin");
        adminId = userRepository.save(u).getId();
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void loginCorrettoRestituisceTokenEUtenteSenzaPassword() throws Exception {
        login("admin@demo.com", "password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.user.email").value("admin@demo.com"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    void emailNormalizzata() throws Exception {
        login(" Admin@Demo.com ", "password").andExpect(status().isOk());
    }

    @Test
    void passwordErrataEUtenteSconosciutoDannoLoStesso401() throws Exception {
        login("admin@demo.com", "sbagliata")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email o password non validi"));
        login("nessuno@demo.com", "password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email o password non validi"));
    }

    @Test
    void tokenContieneRuoloESub() throws Exception {
        String body = login("admin@demo.com", "password").andReturn().getResponse().getContentAsString();
        Jwt jwt = jwtDecoder.decode(JsonPath.read(body, "$.token"));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("admin");
        assertThat(jwt.getSubject()).isEqualTo(adminId.toString());
    }
}
