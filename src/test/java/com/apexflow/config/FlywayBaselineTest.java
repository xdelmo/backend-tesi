package com.apexflow.config;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class FlywayBaselineTest {

    private static final String DB = "apexflow_legacy_test";

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String utente;

    @Value("${spring.datasource.password}")
    private String password;

    private String urlLegacy;

    @BeforeEach
    void creaDatabaseEsistente() throws Exception {
        jdbc.execute("DROP DATABASE IF EXISTS " + DB);
        jdbc.execute("CREATE DATABASE " + DB);
        urlLegacy = url.substring(0, url.lastIndexOf('/') + 1) + DB;
        JdbcTemplate legacy = new JdbcTemplate(new DriverManagerDataSource(urlLegacy, utente, password));
        legacy.execute(new ClassPathResource("db/migration/V1__schema_iniziale.sql")
                .getContentAsString(StandardCharsets.UTF_8));
        legacy.update("insert into users(email, password, name, role) values (' Admin@Demo.com ', 'password', 'A', 'admin')");
    }

    @AfterEach
    void eliminaDatabase() {
        jdbc.execute("DROP DATABASE IF EXISTS " + DB + " WITH (FORCE)");
    }

    @Test
    void databaseCreatoDaHibernateVieneBaselinatoEMigrato() {
        Flyway.configure()
                .dataSource(urlLegacy, utente, password)
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load()
                .migrate();

        JdbcTemplate legacy = new JdbcTemplate(new DriverManagerDataSource(urlLegacy, utente, password));
        List<String> versioni = legacy.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class);
        assertThat(versioni).containsExactly("1", "2");
        assertThat(legacy.queryForObject("select type from flyway_schema_history where version = '1'", String.class))
                .isEqualTo("BASELINE");

        String email = legacy.queryForObject("select email from users", String.class);
        String hash = legacy.queryForObject("select password from users", String.class);
        assertThat(email).isEqualTo("admin@demo.com");
        assertThat(new BCryptPasswordEncoder().matches("password", hash)).isTrue();
        assertThat(legacy.queryForObject(
                "select count(*) from pg_constraint where conname = 'uk_users_email'", Integer.class)).isEqualTo(1);
    }
}
