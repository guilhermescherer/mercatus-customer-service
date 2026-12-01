package com.mercatus.customer.integration.ownership;

import static org.assertj.core.api.Assertions.assertThat;

import com.mercatus.customer.support.TestTokens;
import java.util.HashMap;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CustomerOwnershipIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @DynamicPropertySource
    static void security(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private RestClient client;

    @BeforeEach
    void setUp() {
        client = RestClient.builder().baseUrl("http://localhost:" + port + "/api/v1").build();
    }

    @Test
    void registrationLinksLoginAndTakesEmailFromToken() {
        Login login = Login.create();

        Reply reply = call(HttpMethod.POST, "/customers", login.token(),
                Map.of("name", "Joao", "phone", "11999999999", "email", "ignored@x.com"));

        assertThat(reply.status()).isEqualTo(201);
        assertThat(reply.json().path("identitySubject").asString()).isEqualTo(login.subject());
        assertThat(reply.json().path("email").asString()).isEqualTo(login.email());
    }

    @Test
    void secondRegistrationForSameLoginIs409() {
        Login login = Login.create();
        register(login);

        assertThat(call(HttpMethod.POST, "/customers", login.token(), Map.of("name", "Again")).status())
                .isEqualTo(409);
    }

    @Test
    void registrationWithoutEmailClaimIs422() {
        String token = TestTokens.forSubject(UUID.randomUUID().toString(), null, TestTokens.CUSTOMER);

        assertThat(call(HttpMethod.POST, "/customers", token, Map.of("name", "Joao")).status()).isEqualTo(422);
    }

    @Test
    void meReturnsOwnCustomerOnly() {
        Login login = Login.create();
        String id = register(login);
        register(Login.create());

        Reply reply = call(HttpMethod.GET, "/customers/me", login.token(), null);

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().path("id").asString()).isEqualTo(id);
    }

    @Test
    void meWithoutRegistrationIs404() {
        assertThat(call(HttpMethod.GET, "/customers/me", Login.create().token(), null).status()).isEqualTo(404);
    }

    @Test
    void anotherCustomerGets404OnEveryCustomerRoute() {
        Login owner = Login.create();
        String id = register(owner);
        String addressId = addAddress(id, owner.token());
        String intruder = Login.create().token();

        Map<String, Object> address = address();
        List<Reply> replies = List.of(
                call(HttpMethod.GET, "/customers/" + id, intruder, null),
                call(HttpMethod.PUT, "/customers/" + id, intruder, Map.of("name", "Hacked", "version", 0)),
                call(HttpMethod.GET, "/customers/" + id + "/addresses", intruder, null),
                call(HttpMethod.POST, "/customers/" + id + "/addresses", intruder, address),
                call(HttpMethod.PUT, "/customers/" + id + "/addresses/" + addressId, intruder, address),
                call(HttpMethod.PUT, "/customers/" + id + "/addresses/" + addressId + "/default", intruder, null),
                call(HttpMethod.DELETE, "/customers/" + id + "/addresses/" + addressId, intruder, null));

        assertThat(replies).extracting(Reply::status).containsOnly(404);
        assertThat(replies).extracting(Reply::body).noneMatch(body -> body.contains(owner.email()));
        assertThat(call(HttpMethod.GET, "/customers/" + id, owner.token(), null).json().path("name").asString())
                .isEqualTo("Joao");
    }

    @Test
    void operatorAndServiceReadAnyCustomer() {
        Login owner = Login.create();
        String id = register(owner);
        addAddress(id, owner.token());

        assertThat(call(HttpMethod.GET, "/customers/" + id, TestTokens.operator(), null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.GET, "/customers/" + id + "/addresses", TestTokens.operator(), null).status())
                .isEqualTo(200);
        assertThat(call(HttpMethod.GET, "/customers/" + id, TestTokens.service(), null).status()).isEqualTo(200);
    }

    @Test
    void legacyCustomerWithoutLoginIsVisibleOnlyToOperator() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO customer (id, name, email, phone, status, created_at, updated_at, version)
                VALUES (?, 'Legacy', ?, NULL, 'ACTIVE', now(), now(), 0)
                """, id, "legacy-" + id + "@x.com");

        assertThat(call(HttpMethod.GET, "/customers/" + id, Login.create().token(), null).status()).isEqualTo(404);
        Reply reply = call(HttpMethod.GET, "/customers/" + id, TestTokens.operator(), null);
        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().path("identitySubject").isNull()).isTrue();
    }

    @Test
    void meRefreshesEmailWhenTheLoginEmailChanged() {
        Login login = Login.create();
        register(login);
        Login renamed = new Login(login.subject(), "changed-" + UUID.randomUUID() + "@x.com");

        Reply same = call(HttpMethod.GET, "/customers/me", login.token(), null);
        Reply changed = call(HttpMethod.GET, "/customers/me", renamed.token(), null);
        Reply again = call(HttpMethod.GET, "/customers/me", renamed.token(), null);

        assertThat(same.json().path("email").asString()).isEqualTo(login.email());
        assertThat(same.json().path("version").asLong()).isZero();
        assertThat(changed.json().path("email").asString()).isEqualTo(renamed.email());
        assertThat(changed.json().path("version").asLong()).isEqualTo(1);
        assertThat(again.json().path("version").asLong()).isEqualTo(1);
    }

    @Test
    void ownerUpdateRefreshesEmailFromToken() {
        Login login = Login.create();
        String id = register(login);
        Login renamed = new Login(login.subject(), "renamed-" + UUID.randomUUID() + "@x.com");

        Reply reply = call(HttpMethod.PUT, "/customers/" + id, renamed.token(),
                Map.of("name", "Joao Silva", "phone", "11988887777", "version", 0));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.json().path("email").asString()).isEqualTo(renamed.email());
    }

    private String register(Login login) {
        Reply reply = call(HttpMethod.POST, "/customers", login.token(), Map.of("name", "Joao"));
        assertThat(reply.status()).isEqualTo(201);
        return reply.json().path("id").asString();
    }

    private String addAddress(String customerId, String token) {
        Reply reply = call(HttpMethod.POST, "/customers/" + customerId + "/addresses", token, address());
        assertThat(reply.status()).isEqualTo(201);
        return reply.json().path("addresses").get(0).path("id").asString();
    }

    private static Map<String, Object> address() {
        Map<String, Object> address = new HashMap<>();
        address.put("zipCode", "01001-000");
        address.put("street", "Praca da Se");
        address.put("number", "100");
        address.put("district", "Se");
        address.put("city", "Sao Paulo");
        address.put("state", "SP");
        address.put("asDefault", true);
        return address;
    }

    private Reply call(HttpMethod method, String path, String token, Object body) {
        RestClient.RequestBodySpec request = client.method(method).uri(path)
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(token));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.exchange((req, response) ->
                new Reply(response.getStatusCode().value(), new String(response.getBody().readAllBytes())));
    }

    private record Login(String subject, String email) {

        static Login create() {
            String subject = UUID.randomUUID().toString();
            return new Login(subject, "login-" + subject + "@x.com");
        }

        String token() {
            return TestTokens.forSubject(subject, email, TestTokens.CUSTOMER);
        }
    }

    private record Reply(int status, String body) {

        JsonNode json() {
            return JSON.readTree(body);
        }
    }
}
