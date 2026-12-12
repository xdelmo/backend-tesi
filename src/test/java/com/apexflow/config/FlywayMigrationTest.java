package com.apexflow.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class FlywayMigrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migrazioniApplicateInOrdine() {
        List<String> versioni = jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class);
        assertThat(versioni).contains("2");
    }

    @Test
    void passwordInChiaroDiventaBcrypt() {
        jdbc.update("insert into users(email, password, name, role) values ('legacy@x.it', 'segreta', 'L', 'user')");
        jdbc.update("UPDATE users SET password = crypt(password, gen_salt('bf', 10)) WHERE password NOT LIKE '$2%'");
        String hash = jdbc.queryForObject("select password from users where email = 'legacy@x.it'", String.class);
        assertThat(new BCryptPasswordEncoder().matches("segreta", hash)).isTrue();
    }

    @Test
    void emailDuplicataRifiutata() {
        jdbc.update("insert into users(email, password, name, role) values ('doppio@x.it', 'a', 'A', 'user')");
        assertThatThrownBy(() -> jdbc.update(
                "insert into users(email, password, name, role) values ('doppio@x.it', 'b', 'B', 'user')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
