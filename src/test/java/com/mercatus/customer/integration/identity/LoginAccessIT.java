package com.mercatus.customer.integration.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.customer.infrastructure.identity.outbox.IdentityCommandRelay;
import com.mercatus.customer.support.IdentityProviderStub;
import com.mercatus.customer.support.TestTokens;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginAccessIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    static final IdentityProviderStub keycloak = new IdentityProviderStub();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
        keycloak.register(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    IdentityCommandRelay relay;

    @Autowired
    JdbcTemplate jdbc;

    private RestClient client;

    @BeforeEach
    void setUp() {
        client = RestClient.builder().baseUrl("http://localhost:" + port + "/api/v1").build();
        keycloak.reset();
        jdbc.update("DELETE FROM identity_command");
    }

    @Test
    void deactivationDisablesLoginThroughTheRelay() {
        String subject = UUID.randomUUID().toString();
        String id = register(subject);

        assertThat(changeStatus(id, "deactivate")).isEqualTo("INACTIVE");
        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN PENDING 0");

        relay.relay();

        assertThat(keycloak.calls()).containsExactly(
                "PUT " + subject + " {\"enabled\":false}",
                "POST " + subject + "/logout ");
        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN SENT 0");
    }

    @Test
    void reactivationIsSentAfterDeactivationInOrder() {
        String subject = UUID.randomUUID().toString();
        String id = register(subject);

        changeStatus(id, "deactivate");
        changeStatus(id, "activate");
        relay.relay();

        assertThat(keycloak.calls()).containsExactly(
                "PUT " + subject + " {\"enabled\":false}",
                "POST " + subject + "/logout ",
                "PUT " + subject + " {\"enabled\":true}");
        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN SENT 0", "ENABLE_LOGIN SENT 0");
    }

    @Test
    void identityProviderDownKeepsCommandsPendingInOrderUntilItComesBack() {
        String subject = UUID.randomUUID().toString();
        String id = register(subject);
        keycloak.answerAdminWith(503);

        assertThat(changeStatus(id, "deactivate")).isEqualTo("INACTIVE");
        changeStatus(id, "activate");
        relay.relay();

        assertThat(keycloak.calls()).hasSize(1);
        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN PENDING 1", "ENABLE_LOGIN PENDING 0");

        keycloak.reset();
        relay.relay();

        assertThat(keycloak.calls()).containsExactly(
                "PUT " + subject + " {\"enabled\":false}",
                "POST " + subject + "/logout ",
                "PUT " + subject + " {\"enabled\":true}");
        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN SENT 1", "ENABLE_LOGIN SENT 0");
    }

    @Test
    void unknownLoginIdentityIsDiscarded() {
        String subject = UUID.randomUUID().toString();
        String id = register(subject);
        keycloak.answerAdminWith(404);

        changeStatus(id, "deactivate");
        relay.relay();

        assertThat(commands(subject)).containsExactly("DISABLE_LOGIN DISCARDED 0");
    }

    @Test
    void customerWithoutLoginIdentityProducesNoCommand() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO customer (id, name, email, phone, status, created_at, updated_at, version)
                VALUES (?, 'Legacy', ?, NULL, 'ACTIVE', now(), now(), 0)
                """, id, "legacy-" + id + "@x.com");

        assertThat(changeStatus(id.toString(), "deactivate")).isEqualTo("INACTIVE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_command", Long.class)).isZero();
    }

    private String register(String subject) {
        Map<?, ?> body = client.post().uri("/customers")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(
                        TestTokens.forSubject(subject, subject + "@x.com", TestTokens.CUSTOMER)))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Joao"))
                .retrieve()
                .body(Map.class);
        return (String) body.get("id");
    }

    private String changeStatus(String id, String action) {
        Map<?, ?> body = client.post().uri("/customers/" + id + ":" + action)
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(TestTokens.admin()))
                .retrieve()
                .body(Map.class);
        return (String) body.get("status");
    }

    private List<String> commands(String subject) {
        return jdbc.query("""
                SELECT type, status, attempts FROM identity_command
                WHERE identity_subject = ? ORDER BY created_at, id
                """, (row, n) -> row.getString("type") + " " + row.getString("status") + " " + row.getInt("attempts"),
                subject);
    }
}
