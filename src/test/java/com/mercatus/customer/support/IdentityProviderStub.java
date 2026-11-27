package com.mercatus.customer.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.test.context.DynamicPropertyRegistry;

public final class IdentityProviderStub implements AutoCloseable {

    private static final String USERS = "/admin/realms/mercatus/users/";

    private final HttpServer server;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final AtomicInteger adminStatus = new AtomicInteger(204);

    public IdentityProviderStub() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        server.createContext("/token", exchange -> respond(exchange, 200,
                "{\"access_token\":\"stub-customer-service-token\",\"token_type\":\"Bearer\",\"expires_in\":300}"));
        server.createContext(USERS, exchange -> {
            String path = exchange.getRequestURI().getPath().substring(USERS.length());
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).replace(" ", "");
            calls.add(exchange.getRequestMethod() + " " + path + " " + body);
            respond(exchange, adminStatus.get(), "");
        });
        server.start();
    }

    public void register(DynamicPropertyRegistry registry) {
        String base = "http://localhost:" + server.getAddress().getPort();
        registry.add("customer.identity.admin-url", () -> base + "/admin/realms/mercatus");
        registry.add("spring.security.oauth2.client.provider.mercatus.token-uri", () -> base + "/token");
        registry.add("spring.security.oauth2.client.registration.customer-service.client-secret",
                () -> "test-client-secret");
    }

    public List<String> calls() {
        return List.copyOf(calls);
    }

    public void answerAdminWith(int status) {
        adminStatus.set(status);
    }

    public void reset() {
        calls.clear();
        adminStatus.set(204);
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        if (bytes.length == 0) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
